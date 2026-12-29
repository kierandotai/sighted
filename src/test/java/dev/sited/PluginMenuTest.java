package dev.sited;

import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.ui.ClientToolbar;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import java.util.EnumSet;
import java.util.function.Consumer;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.class)
public class PluginMenuTest
{
    @Mock private Client client;
    @Mock private net.runelite.client.callback.ClientThread clientThread;
    @Mock private ClientToolbar toolbar;
    @Mock private net.runelite.client.ui.overlay.OverlayManager overlays;
    @Mock private ChatMessageManager chat;
    @Mock private SitedConfig config;
    @InjectMocks private SitedPlugin plugin;

    @Test
    @SuppressWarnings("unchecked")
    public void ownerGetsPrivateFeedbackWithoutOpeningAViewerCard() throws Exception
    {
        net.runelite.api.NPC npc = mock(net.runelite.api.NPC.class);
        net.runelite.api.Player owner = mock(net.runelite.api.Player.class);
        net.runelite.api.IndexedObjectSet<net.runelite.api.NPC> npcs = mock(net.runelite.api.IndexedObjectSet.class);
        WorldView view = mock(WorldView.class);
        when(client.getTopLevelWorldView()).thenReturn(view);
        when(client.getFollower()).thenReturn(npc);
        when(client.getLocalPlayer()).thenReturn(owner);
        when(owner.getName()).thenReturn("Example");
        when(npc.getId()).thenReturn(net.runelite.api.gameval.NpcID.KRAKEN_PET);
        doReturn(npcs).when(view).npcs();
        when(npcs.iterator()).thenAnswer(i -> java.util.List.of(npc).iterator());
        net.runelite.api.events.ChatMessage message = new net.runelite.api.events.ChatMessage();
        message.setType(net.runelite.api.ChatMessageType.PUBLICCHAT);
        message.setName("Example");
        message.setMessage("pet 1273");
        SwingUtilities.invokeAndWait(plugin::startUp);
        try
        {
            plugin.onChatMessage(message);
            ArgumentCaptor<QueuedMessage> line = ArgumentCaptor.forClass(QueuedMessage.class);
            verify(chat).queue(line.capture());
            assertTrue(line.getValue().getValue().contains("You reported 1273 attempts"));
            verify(config, never()).server();
        }
        finally
        {
            SwingUtilities.invokeAndWait(plugin::shutDown);
        }
    }

    @Test
    public void previewWorksWithoutJoiningTheFeed() throws Exception
    {
        when(config.banner()).thenReturn(SitedConfig.Banner.ANIMATED);
        SwingUtilities.invokeAndWait(plugin::startUp);
        try
        {
            plugin.onCommandExecuted(new net.runelite.api.events.CommandExecuted("sighted", new String[0]));
            ArgumentCaptor<QueuedMessage> line = ArgumentCaptor.forClass(QueuedMessage.class);
            verify(chat).queue(line.capture());
            assertTrue(line.getValue().getValue().contains("[Sample only]"));
            verify(config, never()).server();
        }
        finally
        {
            SwingUtilities.invokeAndWait(plugin::shutDown);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void packagedPluginHandlesFirstRightClickWithFeedDisabled() throws Exception
    {
        assertEquals(SitedPlugin.class.getProtectionDomain().getCodeSource().getLocation(),
            SightingMenu.class.getProtectionDomain().getCodeSource().getLocation());
        WorldView view = mock(WorldView.class);
        Scene scene = mock(Scene.class);
        Tile tile = mock(Tile.class);
        GameObject tree = mock(GameObject.class);
        ObjectComposition def = mock(ObjectComposition.class);
        Menu menu = mock(Menu.class);
        MenuEntry entry = mock(MenuEntry.class);
        MenuEntry added = mock(MenuEntry.class, RETURNS_SELF);
        MenuOpened event = new MenuOpened();
        event.setMenuEntries(new MenuEntry[]{entry});
        when(config.alerts()).thenReturn(ChatAlerts.Mode.ALL_WORLDS);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getWorld()).thenReturn(420);
        when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
        when(client.getTopLevelWorldView()).thenReturn(view);
        when(client.getMenu()).thenReturn(menu);
        when(menu.getMenuEntries()).thenReturn(event.getMenuEntries());
        when(menu.createMenuEntry(1)).thenReturn(added);
        when(entry.getType()).thenReturn(MenuAction.GAME_OBJECT_FIRST_OPTION);
        when(entry.getIdentifier()).thenReturn(ObjectID.TREE);
        when(view.isTopLevel()).thenReturn(true);
        when(view.getScene()).thenReturn(scene);
        when(scene.getTiles()).thenReturn(new Tile[][][]{{{tile}}});
        when(tile.getGameObjects()).thenReturn(new GameObject[]{tree});
        when(tree.getId()).thenReturn(ObjectID.TREE);
        when(client.getObjectDefinition(ObjectID.TREE)).thenReturn(def);
        when(def.getName()).thenReturn("Tree");

        SwingUtilities.invokeAndWait(plugin::startUp);
        verify(overlays).add(any(SightingOverlay.class));
        try
        {
            plugin.onMenuOpened(event);
            verify(added).setOption("Test sighting");
            ArgumentCaptor<Consumer<MenuEntry>> action = ArgumentCaptor.forClass(Consumer.class);
            verify(added).onClick(action.capture());
            action.getValue().accept(added);
            ArgumentCaptor<QueuedMessage> line = ArgumentCaptor.forClass(QueuedMessage.class);
            verify(chat).queue(line.capture());
            assertEquals("[Sighted] [Test only] W420 · Tree · Nothing posted.", line.getValue().getValue());
        }
        finally
        {
            SwingUtilities.invokeAndWait(plugin::shutDown);
            verify(overlays).remove(any(SightingOverlay.class));
        }
    }
}
