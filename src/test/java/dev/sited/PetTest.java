package dev.sited;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import net.runelite.api.*;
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
            PetCard card = new PetCard(pet.online(false, true), () -> {}, ignored -> fail());
            assertTrue(visibleText(card).contains("Unknown"));
            assertFalse(visibleText(card).contains("123"));
            assertFalse(visibleText(card).contains("HiScores"));
            card.showReport(1273);
            assertTrue(visibleText(card).contains("1,273"));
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
    public void lookupMatchesCosmeticFormsButSeparatesOtherPetsAndOwners()
    {
        String id = PetSharing.id("Test Name", 8729);
        assertEquals(id, PetSharing.id("test_name", 8737));
        assertNotEquals(id, PetSharing.id("other", 8737));
        assertNotEquals(id, PetSharing.id("Test Name", pet.id));
        String lookup = new com.google.gson.Gson().toJson(PetSharing.lookup(pet));
        assertFalse(lookup.contains("Example"));
        assertFalse(lookup.contains("token"));
        assertFalse(lookup.contains("count"));
    }

    @Test
    public void viewerOptInAndMissingOrUnavailableRecordAreDistinct() throws Exception
    {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            List<PetCard.Action> events = new ArrayList<>();
            PetCard disabled = new PetCard(pet, () -> {}, events::add);
            assertTrue(visibleText(disabled).contains("Enable pet lookup"));
            assertFalse(visibleText(disabled).contains("Share on Sighted"));
            for (java.awt.Component child : disabled.getComponents())
                if (child instanceof javax.swing.JButton && "Enable pet lookup".equals(((javax.swing.JButton) child).getText()))
                    ((javax.swing.JButton) child).doClick();
            assertEquals(List.of(PetCard.Action.ENABLE), events);
            PetCard active = new PetCard(pet.online(false, true), () -> {}, events::add);
            active.showReport(0);
            assertTrue(visibleText(active).contains("No shared count"));
            active.showReport(-1);
            assertTrue(visibleText(active).contains("Lookup unavailable"));
            assertFalse(visibleText(active).contains("No shared count"));
        });
    }

    @Test
    public void lateReplyCannotChangeAnotherCard() throws Exception
    {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            SitedPanel panel = new SitedPanel(() -> 330);
            PetInfo now = pet.online(false, true);
            panel.showPet(now, ignored -> fail());
            PetCard card = (PetCard) panel.getComponent(0);
            panel.report(pet, 456);
            assertFalse(visibleText(card).contains("456"));
            panel.report(now, 123);
            assertTrue(visibleText(card).contains("123"));
            assertTrue(visibleText(card).contains("Unverified"));
        });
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
        new PetMenu(client, cards::add).addEntries(opened);
        verify(added).setOption("Pet info");
        ArgumentCaptor<Consumer<MenuEntry>> action = ArgumentCaptor.forClass(Consumer.class);
        verify(added).onClick(action.capture());
        action.getValue().accept(added);
        assertEquals("Example", cards.get(0).owner);
        assertEquals(0, cards.get(0).attempts);
        when(walk.getType()).thenReturn(MenuAction.EXAMINE_NPC);
        when(walk.getNpc()).thenReturn(npc);
        new SightingMenu(client, report -> fail()).addEntries(opened);
        verify(menu, times(1)).createMenuEntry(1);
    }
}
