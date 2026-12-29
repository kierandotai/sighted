package dev.sited;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.NPC;

final class PetInfo
{
    private static final Map<Integer, Guide> GUIDES = new HashMap<>();

    static
    {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
            PetInfo.class.getResourceAsStream("pets.txt"), StandardCharsets.UTF_8)))
        {
            String line;
            while ((line = reader.readLine()) != null)
            {
                String[] fields = line.split("[|]", -1);
                String[] forms = fields[0].split(",");
                Guide guide = new Guide(Integer.parseInt(forms[0]), fields[1], fields[2]);
                for (String id : forms)
                    if (GUIDES.put(Integer.parseInt(id), guide) != null)
                        throw new IllegalArgumentException("Duplicate pet " + id);
            }
        }
        catch (IOException e)
        {
            throw new ExceptionInInitializerError(e);
        }
    }

    static final class Guide
    {
        final int family;
        final String method;
        final String odds;

        Guide(int family, String method, String odds)
        {
            this.family = family;
            this.method = method;
            this.odds = odds;
        }
    }

    final int id;
    final String name;
    final String owner;
    final Guide guide;
    final NPC follower;
    final int attempts;
    final boolean own;
    final boolean captured;
    final boolean sharing;
    final boolean lookup;

    PetInfo(int id, String name, String owner, NPC follower, int attempts, boolean own)
    {
        this(id, name, owner, follower, attempts, own, false, false, false);
    }

    private PetInfo(int id, String name, String owner, NPC follower, int attempts, boolean own, boolean captured, boolean sharing, boolean lookup)
    {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.own = own;
        this.follower = follower;
        this.attempts = attempts;
        this.captured = captured;
        this.sharing = sharing;
        this.lookup = lookup;
        guide = GUIDES.getOrDefault(id, new Guide(id, "See the pet's Wiki entry.", "Rate unconfirmed"));
    }

    PetInfo withRecord(PetRecords.Entry entry)
    {
        return new PetInfo(id, name, owner, follower, entry == null ? 0 : entry.count, own, entry != null && entry.captured, sharing, lookup);
    }

    PetInfo online(boolean sharing, boolean lookup)
    {
        return new PetInfo(id, name, owner, follower, attempts, own, captured, sharing, lookup);
    }

    String countMessage(int count)
    {
        String source = own ? (captured ? "auto-captured" : "entered by you") : "shared for " + owner + ", unverified";
        return name + " · " + count + " attempts when earned (" + source + ")";
    }

    static int family(int id) { return known(id) ? GUIDES.get(id).family : id; }
    static boolean known(int id) { return GUIDES.containsKey(id); }
}
