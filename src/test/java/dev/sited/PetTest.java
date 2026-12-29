package dev.sited;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import net.runelite.api.*;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PetTest
{
    private final PetInfo pet = new PetInfo(NpcID.KRAKEN_PET, "Kraken", "Example", null, 0, false);

    @Test
    public void catalogueDoesNotInferAttemptsFromDropOdds()
    {
        assertTrue(PetInfo.known(NpcID.KRAKEN_PET));
        assertFalse(PetInfo.known(NpcID.SLAYER_KRAKEN_BOSS));
        assertEquals("1 in 3,000", pet.guide.odds);
        assertEquals(0, pet.attempts);
    }

    @Test
    public void cardShowsOnlyEarnedAttempts() throws Exception
    {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            PetCard card = new PetCard(pet, () -> {}, ignored -> fail());
            assertTrue(visibleText(card).contains("Unknown"));
            assertFalse(visibleText(card).contains("123"));
            assertFalse(visibleText(card).contains("HiScores"));
            card.showReport(1273);
            assertTrue(visibleText(card).contains("1,273 · Owner reported"));
            assertFalse(visibleText(card).contains("Unknown"));
            assertFalse(visibleText(card).contains("Only the owner"));
        });
    }

    private String visibleText(PetCard card)
    {
        StringBuilder result = new StringBuilder();
        for (java.awt.Component component : card.getComponents())
        {
            if (!component.isVisible()) continue;
            if (component instanceof javax.swing.JLabel) result.append(((javax.swing.JLabel) component).getText());
            if (component instanceof javax.swing.JButton) result.append(((javax.swing.JButton) component).getText());
        }
        return result.toString();
    }

    @Test
    @SuppressWarnings("unchecked")
    public void public123Replaces456EvenWhenThePetPanelIsHidden() throws Exception
    {
        Client client = mock(Client.class);
        NPC npc = mock(NPC.class);
        Player owner = mock(Player.class);
        when(owner.getName()).thenReturn("Example");
        when(npc.getId()).thenReturn(NpcID.KRAKEN_PET);
        when(npc.getInteracting()).thenReturn(owner);
        WorldView view = mock(WorldView.class);
        IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
        when(npcs.iterator()).thenAnswer(i -> List.of(npc).iterator());
        doReturn(npcs).when(view).npcs();
        when(client.getTopLevelWorldView()).thenReturn(view);
        PetReports reports = new PetReports();
        ChatMessage event = new ChatMessage();
        event.setType(ChatMessageType.PUBLICCHAT);
        event.setName("Example");
        event.setMessage("pet 456");
        assertSame(npc, reports.accept(client, event));
        PetInfo open = new PetInfo(npc.getId(), "Kraken", "Example", npc, reports.count(npc, "Example"), false);
        assertEquals(456, open.attempts);
        event.setMessage("pet 123");
        assertSame(npc, reports.accept(client, event));
        assertEquals("pet 123", event.getMessage());
        int updated = reports.count(npc, "Example");
        assertEquals(123, updated);
        assertEquals("Kraken · 123 attempts when earned (reported by Example)", open.countMessage(updated));
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            SitedPanel panel = new SitedPanel(() -> 330);
            panel.showPet(open, ignored -> fail());
            PetCard card = (PetCard) panel.getComponent(0);
            assertFalse(card.isShowing());
            assertTrue(visibleText(card).contains("456 · Owner reported"));
            panel.report(open, updated);
            assertTrue(visibleText(card).contains("123 · Owner reported"));
            assertFalse(visibleText(card).contains("456"));
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    public void requiresOwnerAndSelectedPetInPublicChat()
    {
        Client client = mock(Client.class);
        NPC npc = mock(NPC.class);
        Player owner = mock(Player.class);
        when(owner.getName()).thenReturn("Example");
        when(npc.getId()).thenReturn(NpcID.KRAKEN_PET);
        when(npc.getInteracting()).thenReturn(owner);
        WorldView view = mock(WorldView.class);
        IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
        when(npcs.iterator()).thenAnswer(i -> List.of(npc).iterator());
        doReturn(npcs).when(view).npcs();
        when(client.getTopLevelWorldView()).thenReturn(view);
        PetReports reports = new PetReports();
        ChatMessage event = new ChatMessage();
        event.setType(ChatMessageType.PUBLICCHAT);
        event.setName("Example");
        event.setMessage("Pet 1,273");
        assertSame(npc, reports.accept(client, event));
        assertEquals(1273, reports.count(npc, "Example"));
        assertEquals(0, reports.count(npc, "Stranger"));
        event.setMessage("pet123");
        assertSame(npc, reports.accept(client, event));
        assertEquals(123, reports.count(npc, "Example"));
        event.setMessage("Pet 6640 127");
        assertSame(npc, reports.accept(client, event));
        assertEquals(127, reports.count(npc, "Example"));
        event.setName("Stranger");
        event.setMessage("pet 123");
        assertNull(reports.accept(client, event));
        event.setName("Example");
        for (String bad : List.of("Pet 6641 127", "pet 0", "123", "pet 1,23", "pet 1234567890", "pet 123 pls"))
        {
            event.setMessage(bad);
            assertNull(reports.accept(client, event));
        }
        event.setMessage("pet 123");
        event.setType(ChatMessageType.PRIVATECHAT);
        assertNull(reports.accept(client, event));
        event.setType(ChatMessageType.PUBLICCHAT);
        NPC other = mock(NPC.class);
        when(other.getId()).thenReturn(NpcID.KRAKEN_PET);
        when(other.getInteracting()).thenReturn(owner);
        when(npcs.iterator()).thenAnswer(i -> List.of(npc, other).iterator());
        assertNull(reports.accept(client, event));
        assertEquals(0, reports.count(other, "Example"));
        assertEquals(127, reports.count(npc, "Example"));
        reports.forget(npc);
        assertEquals(0, reports.count(npc, "Example"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void otherPlayersPetHasNoNativeMenuAndCannotBeShared()
    {
        Client client = mock(Client.class);
        NPC npc = mock(NPC.class);
        Player owner = mock(Player.class);
        when(owner.getName()).thenReturn("Example");
        when(npc.getId()).thenReturn(NpcID.KRAKEN_PET);
        when(npc.getInteracting()).thenReturn(owner);
        when(npc.getName()).thenReturn("Kraken");
        when(npc.getConvexHull()).thenReturn(new Rectangle(10, 10, 20, 20));
        WorldView view = mock(WorldView.class);
        when(view.isTopLevel()).thenReturn(true);
        IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
        when(npcs.iterator()).thenAnswer(i -> List.of(npc).iterator());
        when(npcs.byIndex(0)).thenReturn(npc);
        doReturn(npcs).when(view).npcs();
        when(client.getTopLevelWorldView()).thenReturn(view);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
        when(client.getMouseCanvasPosition()).thenReturn(new Point(16, 16));
        Menu menu = mock(Menu.class);
        when(client.getMenu()).thenReturn(menu);
        MenuEntry walk = mock(MenuEntry.class);
        when(walk.getType()).thenReturn(MenuAction.WALK);
        MenuOpened opened = new MenuOpened();
        opened.setMenuEntries(new MenuEntry[]{walk});
        when(menu.getMenuEntries()).thenReturn(opened.getMenuEntries());
        MenuEntry added = mock(MenuEntry.class, RETURNS_SELF);
        when(menu.createMenuEntry(1)).thenReturn(added);
        List<PetInfo> cards = new ArrayList<>();
        PetReports reports = new PetReports();
        ChatMessage reply = new ChatMessage();
        reply.setType(ChatMessageType.PUBLICCHAT);
        reply.setName("Example");
        reply.setMessage("pet 321");
        assertSame(npc, reports.accept(client, reply));
        new PetMenu(client, reports, cards::add).addEntries(opened);
        verify(added).setOption("Pet info");
        ArgumentCaptor<Consumer<MenuEntry>> action = ArgumentCaptor.forClass(Consumer.class);
        verify(added).onClick(action.capture());
        action.getValue().accept(added);
        assertEquals("Example", cards.get(0).owner);
        assertEquals(321, cards.get(0).attempts);
        reports.clear();
        assertEquals(0, reports.count(npc, "Example"));
        when(walk.getType()).thenReturn(MenuAction.EXAMINE_NPC);
        when(walk.getNpc()).thenReturn(npc);
        new SightingMenu(client, report -> fail()).addEntries(opened);
        verify(menu, times(1)).createMenuEntry(1);
    }
}
