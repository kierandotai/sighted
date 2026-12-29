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
    private final PetInfo pet = new PetInfo(NpcID.KRAKEN_PET, "Kraken");

    @Test
    public void catalogueProvidesMethodsOddsAndCosmeticForms()
    {
        assertTrue(PetInfo.known(NpcID.KRAKEN_PET));
        assertFalse(PetInfo.known(NpcID.SLAYER_KRAKEN_BOSS));
        assertEquals("1 in 3,000", pet.guide.odds);
        assertSame(new PetInfo(8729, "Youngllef").guide, new PetInfo(8737, "Youngllef").guide);
        assertEquals("Rate unconfirmed", new PetInfo(-1, "New pet").guide.odds);
    }

    @Test
    public void cardWorksOfflineWithoutCountOrSharingControls() throws Exception
    {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            SitedPanel panel = new SitedPanel(() -> 330);
            panel.showPet(pet);
            PetCard card = java.util.Arrays.stream(panel.getComponents())
                .filter(PetCard.class::isInstance).map(PetCard.class::cast).findFirst().orElseThrow();
            String text = visibleText(card);
            assertTrue(text.contains("Kraken"));
            assertTrue(text.contains("Slayer task"));
            assertTrue(text.contains("1 in 3,000"));
            assertTrue(text.contains("Open OSRS Wiki"));
            assertFalse(text.contains("Attempts"));
            assertFalse(text.contains("Unknown"));
            assertFalse(text.contains("Share"));
            assertFalse(text.contains("lookup"));
            for (java.awt.Component child : card.getComponents())
                if (child instanceof javax.swing.JButton && "Back to sightings".equals(((javax.swing.JButton) child).getText()))
                    ((javax.swing.JButton) child).doClick();
            assertNull(card.getParent());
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
    public void otherPlayersPetHasNoNativeMenuAndCannotBeShared()
    {
        Client client = mock(Client.class);
        NPC npc = mock(NPC.class);
        when(npc.getId()).thenReturn(NpcID.KRAKEN_PET);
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
        assertEquals("Kraken", cards.get(0).name);
        assertEquals("1 in 3,000", cards.get(0).guide.odds);
        verify(npc, never()).getInteracting();
        when(walk.getType()).thenReturn(MenuAction.EXAMINE_NPC);
        when(walk.getNpc()).thenReturn(npc);
        new SightingMenu(client, report -> fail()).addEntries(opened);
        verify(menu, times(1)).createMenuEntry(1);
    }
}
