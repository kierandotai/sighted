package dev.sited;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.TileItem;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.Text;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;

final class Sighting
{
    private static final Map<Integer, String> IMPLINGS = Map.of(
        NpcID.II_IMPLING_TYPE_10, "dragon", NpcID.II_IMPLING_TYPE_11, "lucky",
        NpcID.II_IMPLING_TYPE_9, "ninja");
    private static final Map<Integer, Integer> STARS = Map.of(
        ObjectID.STAR_SIZE_ONE_STAR, 1, ObjectID.STAR_SIZE_TWO_STAR, 2,
        ObjectID.STAR_SIZE_THREE_STAR, 3, ObjectID.STAR_SIZE_FOUR_STAR, 4,
        ObjectID.STAR_SIZE_FIVE_STAR, 5, ObjectID.STAR_SIZE_SIX_STAR, 6,
        ObjectID.STAR_SIZE_SEVEN_STAR, 7, ObjectID.STAR_SIZE_EIGHT_STAR, 8,
        ObjectID.STAR_SIZE_NINE_STAR, 9);
    private static final String[] COMPASS = {"E", "NE", "N", "NW", "W", "SW", "S", "SE"};
    private static final Set<String> DIRECTIONS = Set.of(COMPASS);
    private static final Map<String, Landmark> PLACES = new LinkedHashMap<>();
    private static final Pattern REPORT_ID = Pattern.compile("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}");
    private static final Pattern ITEM = Pattern.compile("item:([1-9][0-9]{0,4})");
    static final long MIN_LOOT_GP = 10000;
    private static final Pattern GRID = Pattern.compile("g([1-9][0-9]{0,2})-([1-9][0-9]{0,2})-[0-3]");

    static
    {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
            Sighting.class.getResourceAsStream("places.csv"), StandardCharsets.UTF_8)))
        {
            String line;
            while ((line = reader.readLine()) != null)
            {
                String[] parts = line.split(",");
                PLACES.put(parts[0], new Landmark(parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
            }
        }
        catch (IOException e)
        {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class Landmark
    {
        final String name;
        final int x;
        final int y;

        Landmark(String name, int x, int y)
        {
            this.name = name;
            this.x = x;
            this.y = y;
        }
    }

    final String kind;
    final int world;
    final String area;
    final String dir;
    final int tier;
    String id; // Opaque report ID supplied by the community service for flags.
    Long ageMs; // Assigned only by the service. Null on outgoing reports.
    Integer quantity;
    Long value;
    Integer ttlMs;
    private transient String displayName;

    Sighting(String kind, int world, String area, String dir, int tier)
    {
        this.kind = kind;
        this.world = world;
        this.area = area;
        this.dir = dir;
        this.tier = tier;
    }

    static boolean isImpling(int id) { return IMPLINGS.containsKey(id); }
    static boolean isStar(int id) { return STARS.containsKey(id); }

    static Sighting locate(boolean npc, int id, int world, WorldPoint point)
    {
        if (npc ? !isImpling(id) : !isStar(id)) return null;
        return locate(npc ? IMPLINGS.get(id) : "star", npc ? 0 : STARS.get(id), world, point);
    }

    static Sighting loot(Client client, ItemManager prices, TileItem item, int world, WorldPoint point)
    {
        int id = item.getId();
        int tick = client.getTickCount();
        if (id <= 0 || id >= 40000 || item.getQuantity() < 1 || item.isPrivate() ||
            item.getOwnership() == TileItem.OWNERSHIP_GROUP || item.getVisibleTime() > tick ||
            (item.getOwnership() != TileItem.OWNERSHIP_NONE && item.getVisibleTime() <= 0)) return null;
        long remaining = ((long) item.getDespawnTime() - tick) * 600L - 1200;
        if (remaining < 10000) return null;
        Sighting row = locate("item:" + id, 0, world, point);
        if (row == null) return null;
        row.quantity = item.getQuantity();
        row.ttlMs = (int) Math.min(45000, remaining);
        return row.resolve(client, prices) ? row : null;
    }

    // A remote report cannot set its own name or override the local value threshold.
    boolean resolve(Client client, ItemManager prices)
    {
        if (!kind.startsWith("item:")) return true;
        int id = Integer.parseInt(kind.substring(5));
        if (id != ItemID.COINS && !client.getItemDefinition(id).isTradeable()) return false;
        long price = id == ItemID.COINS ? 1 : prices.getItemPrice(id);
        if (price <= 0 || price > Integer.MAX_VALUE) return false;
        value = price * quantity;
        if (value < MIN_LOOT_GP) return false;
        String name = client.getItemDefinition(id).getName();
        if (name == null || name.equalsIgnoreCase("null")) return false;
        displayName = Text.removeTags(name).trim();
        return !displayName.isEmpty();
    }

    private boolean validTarget()
    {
        if (ITEM.matcher(kind).matches())
            return tier == 0 && Integer.parseInt(kind.substring(5)) < 40000 &&
                quantity != null && quantity > 0 && value != null && value >= MIN_LOOT_GP &&
                ttlMs != null && ttlMs >= 10000 && ttlMs <= 45000;
        if (quantity != null || value != null || ttlMs != null) return false;
        return "star".equals(kind) ? tier >= 1 && tier <= 9 : tier == 0 && IMPLINGS.containsValue(kind);
    }

    private static boolean allowedGrid(int gx, int gy)
    {
        return gx >= 16 && gx < 128 && gy >= 64 && gy < 128 &&
            !(gx >= 92 && gx < 106 && gy >= 110);
    }

    private static boolean gridArea(String area)
    {
        java.util.regex.Matcher m = GRID.matcher(area);
        return m.matches() && allowedGrid(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
    }

    private static Sighting locate(String kind, int tier, int world, WorldPoint point)
    {
        if (point == null || point.getPlane() < 0 || point.getPlane() > 3 || world < 301 || world > 999) return null;
        int x = point.getX(), y = point.getY();
        if (!allowedGrid(x >> 5, y >> 5)) return null;
        String area = null;
        int best = 64 * 64 + 1;
        for (Map.Entry<String, Landmark> entry : PLACES.entrySet())
        {
            Landmark place = entry.getValue();
            int dx = x - place.x, dy = y - place.y;
            int distance = dx * dx + dy * dy;
            if (distance < best)
            {
                best = distance;
                area = entry.getKey();
            }
        }
        if (area == null || point.getPlane() != 0)
        {
            String grid = "g" + (x >> 5) + "-" + (y >> 5) + "-" + point.getPlane();
            return new Sighting(kind, world, grid, "near", tier);
        }
        Landmark place = PLACES.get(area);
        double angle = Math.atan2(y - place.y, x - place.x);
        String dir = best <= 144 ? "near" : COMPASS[Math.floorMod((int) Math.round(angle * 4 / Math.PI), 8)];
        return new Sighting(kind, world, area, dir, tier);
    }

    boolean valid()
    {
        return (id == null || REPORT_ID.matcher(id).matches()) && kind != null && world >= 301 && world <= 999 && area != null &&
            (PLACES.containsKey(area) || ("near".equals(dir) && gridArea(area))) &&
            dir != null && ("near".equals(dir) || DIRECTIONS.contains(dir)) &&
            validTarget() &&
            ageMs != null && ageMs >= 0 && ageMs < lifetime();
    }

    long lifetime() { return ttlMs != null ? ttlMs : tier == 0 ? 90000 : 300000; }

    String title()
    {
        if (displayName != null) return (quantity > 1 ? String.format(java.util.Locale.US, "%,d × ", quantity) : "") + displayName;
        return tier > 0 ? "Crashed star · T" + tier :
            Character.toUpperCase(kind.charAt(0)) + kind.substring(1) + " impling";
    }

    String location()
    {
        if (!PLACES.containsKey(area))
        {
            String[] parts = area.substring(1).split("-");
            return "~" + (Integer.parseInt(parts[0]) * 32 + 16) + ", " +
                (Integer.parseInt(parts[1]) * 32 + 16) + ("0".equals(parts[2]) ? "" : " · F" + parts[2]);
        }
        return ("near".equals(dir) ? "" : dir + " of ") + PLACES.get(area).name;
    }
}
