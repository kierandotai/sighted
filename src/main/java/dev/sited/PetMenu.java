package dev.sited;

import java.awt.Shape;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.events.MenuOpened;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.util.Text;

final class PetMenu
{
    private final Client client;
    private final Consumer<PetInfo> inspect;
    private final PetReports reports;

    PetMenu(Client client, PetReports reports, Consumer<PetInfo> inspect)
    {
        this.client = client;
        this.inspect = inspect;
        this.reports = reports;
    }

    void addEntries(MenuOpened event)
    {
        if (client.getGameState() != GameState.LOGGED_IN) return;
        WorldView view = client.getTopLevelWorldView();
        if (view == null) return;
        Set<Integer> offered = new HashSet<>();
        boolean scene = false;
        for (MenuEntry entry : event.getMenuEntries())
        {
            if (entry.getWorldViewId() != view.getId()) continue;
            if (entry.getType() == MenuAction.WALK) scene = true;
            NPC npc = entry.getNpc();
            if (npc != null && isPet(npc)) add(npc, view, offered);
        }

        // Other players' pets can lack native menu entries. Hit-test only on scene right-clicks.
        Point mouse = client.getMouseCanvasPosition();
        if (!scene || mouse == null) return;
        for (NPC npc : view.npcs())
        {
            if (npc == null || offered.contains(npc.getIndex()) || !isPet(npc)) continue;
            Shape hull = npc.getConvexHull();
            if (hull != null && hull.contains(mouse.getX(), mouse.getY())) add(npc, view, offered);
        }
    }

    static boolean isPet(NPC npc)
    {
        if (PetInfo.known(npc.getId())) return true;
        NPCComposition def = npc.getComposition();
        return def != null && def.isFollower();
    }

    static String owner(Client client, NPC npc)
    {
        Actor following = npc == client.getFollower() ? client.getLocalPlayer() : npc.getInteracting();
        return following instanceof Player ? following.getName() : null;
    }

    private void add(NPC npc, WorldView view, Set<Integer> offered)
    {
        int index = npc.getIndex(), id = npc.getId();
        if (!offered.add(index) || client.getMenu().getMenuEntries().length >= 499) return;
        String name = npc.getName();
        if (name == null || name.isBlank()) return;
        String label = Text.removeTags(name);
        int world = client.getWorld();
        client.getMenu().createMenuEntry(1).setType(MenuAction.RUNELITE_LOW_PRIORITY)
            .setOption("Pet info").setTarget("<col=ffcf80>" + label).onClick(entry -> {
                if (client.getGameState() != GameState.LOGGED_IN || world != client.getWorld() ||
                    client.getTopLevelWorldView() != view || view.npcs().byIndex(index) != npc || npc.getId() != id) return;
                String owner = owner(client, npc);
                inspect.accept(new PetInfo(id, label, owner, HiscoreEndpoint.fromWorldTypes(client.getWorldType()),
                    npc, reports.count(npc, owner)));
            });
    }
}
