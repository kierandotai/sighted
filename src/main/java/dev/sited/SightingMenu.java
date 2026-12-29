package dev.sited;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.client.game.ItemManager;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Tile;
import net.runelite.api.TileItem;
import net.runelite.api.TileObject;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.MenuOpened;
import net.runelite.client.util.Text;
import net.runelite.api.gameval.VarbitID;

final class SightingMenu
{
    private final Consumer<String> practice;
    private final ItemManager prices;
    private final Client client;
    private final Consumer<Sighting> share;
    private final Consumer<Runnable> authorize;

    SightingMenu(Client client, Consumer<Sighting> share)
    {
        this(client, Runnable::run, share, ignored -> {}, null);
    }

    SightingMenu(Client client, Consumer<Runnable> authorize, Consumer<Sighting> share,
        Consumer<String> practice, ItemManager prices)
    {
        this.client = client;
        this.authorize = authorize;
        this.share = share;
        this.practice = practice;
        this.prices = prices;
    }

    private boolean eligible(WorldView view)
    {
        if (client.getGameState() != GameState.LOGGED_IN || view == null || view.isInstance() ||
            !view.isTopLevel() || client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) != 0)
            return false;
        for (WorldType type : client.getWorldType())
        {
            if (type != WorldType.MEMBERS && type != WorldType.SKILL_TOTAL) return false;
        }
        return true;
    }

    void addEntries(MenuOpened event)
    {
        WorldView view = client.getTopLevelWorldView();
        if (!eligible(view)) return;
        int here = client.getWorld();
        Set<Object> offered = new HashSet<>();
        for (MenuEntry entry : event.getMenuEntries())
        {
            if (entry.getWorldViewId() != view.getId()) continue;
            MenuAction action = entry.getType();
            if (event.getMenuEntries().length + offered.size() >= 499) break;
            if (action == MenuAction.NPC_FIRST_OPTION || action == MenuAction.NPC_SECOND_OPTION ||
                action == MenuAction.NPC_THIRD_OPTION || action == MenuAction.NPC_FOURTH_OPTION ||
                action == MenuAction.NPC_FIFTH_OPTION || action == MenuAction.EXAMINE_NPC)
            {
                NPC npc = entry.getNpc();
                if (npc == null || !Sighting.isImpling(npc.getId()) || !offered.add(npc)) continue;
                int index = npc.getIndex(), id = npc.getId();
                offer(view, here, () -> {
                    if (view.npcs().byIndex(index) != npc || npc.getId() != id) return null;
                    return Sighting.locate(true, id, here, npc.getWorldLocation());
                });
            }
            else if (action == MenuAction.GAME_OBJECT_FIRST_OPTION || action == MenuAction.GAME_OBJECT_SECOND_OPTION ||
                action == MenuAction.GAME_OBJECT_THIRD_OPTION || action == MenuAction.GAME_OBJECT_FOURTH_OPTION ||
                action == MenuAction.GAME_OBJECT_FIFTH_OPTION || action == MenuAction.EXAMINE_OBJECT)
            {
                int id = entry.getIdentifier();
                int x = entry.getParam0(), y = entry.getParam1();
                TileObject target = objectAt(tileAt(view, x, y), id);
                if (target == null || !offered.add(target)) continue;
                if (Sighting.isStar(id))
                {
                    offer(view, here, () -> objectAt(tileAt(view, x, y), id) == target
                        ? Sighting.locate(false, id, here, target.getWorldLocation()) : null);
                    continue;
                }
                ObjectComposition definition = client.getObjectDefinition(id);
                if (definition == null) continue;
                if (definition.getImpostorIds() != null) definition = definition.getImpostor();
                if (definition == null || definition.getName() == null) continue;
                String name = Text.removeTags(definition.getName());
                if (name.matches("(?i)(.* )?(tree|trees|oak|willow|maple|yew|redwood)") &&
                    client.getMenu().getMenuEntries().length < 499)
                {
                    client.getMenu().createMenuEntry(1).setType(MenuAction.RUNELITE_LOW_PRIORITY)
                        .setOption("Test sighting").setTarget("<col=ffd27a>" + name).onClick(click ->
                            practice.accept("[Test only] W" + here + " · " + name + " · Nothing posted."));
                }
            }
            else if (action == MenuAction.GROUND_ITEM_FIRST_OPTION || action == MenuAction.GROUND_ITEM_SECOND_OPTION ||
                action == MenuAction.GROUND_ITEM_THIRD_OPTION || action == MenuAction.GROUND_ITEM_FOURTH_OPTION ||
                action == MenuAction.GROUND_ITEM_FIFTH_OPTION || action == MenuAction.EXAMINE_ITEM_GROUND)
            {
                int x = entry.getParam0(), y = entry.getParam1(), id = entry.getIdentifier();
                Tile tile = tileAt(view, x, y);
                TileItem item = publicItem(tile, id);
                if (item == null || !offered.add(item)) continue;
                offer(view, here, () -> tileAt(view, x, y) == tile && publicItem(tile, id) == item
                    ? Sighting.loot(client, prices, item, here, tile.getWorldLocation()) : null);
            }
        }
    }

    private static Tile tileAt(WorldView view, int x, int y)
    {
        Tile[][] plane = view.getScene().getTiles()[view.getPlane()];
        if (x < 0 || x >= plane.length || y < 0 || y >= plane[x].length) return null;
        return plane[x][y];
    }

    private TileItem publicItem(Tile tile, int id)
    {
        if (tile == null) return null;
        java.util.List<TileItem> items = tile.getGroundItems();
        if (items == null) return null;
        for (TileItem item : items)
            if (item.getId() == id && !item.isPrivate() && item.getOwnership() != TileItem.OWNERSHIP_GROUP &&
                item.getVisibleTime() <= client.getTickCount()) return item;
        return null;
    }

    private static TileObject objectAt(Tile tile, int id)
    {
        if (tile == null) return null;
        for (GameObject object : tile.getGameObjects())
            if (object != null && object.getId() == id) return object;
        for (TileObject object : new TileObject[]{tile.getWallObject(), tile.getDecorativeObject(), tile.getGroundObject()})
            if (object != null && object.getId() == id) return object;
        return null;
    }

    private void offer(WorldView view, int here, Supplier<Sighting> resolve)
    {
        Sighting initial = resolve.get();
        if (initial == null) return;
        int floor = view.getPlane();
        if (client.getMenu().getMenuEntries().length >= 499) return;
        client.getMenu().createMenuEntry(1).setType(MenuAction.RUNELITE_LOW_PRIORITY)
            .setOption("Share sighting").setTarget("<col=ffd27a>" + initial.title()).onClick(entry -> authorize.accept(() -> {
                Sighting report = here == client.getWorld() && view == client.getTopLevelWorldView() && floor == view.getPlane() &&
                    eligible(view) ? resolve.get() : null;
                share.accept(report != null && initial.kind.equals(report.kind) ? report : null);
            }));
    }
}
