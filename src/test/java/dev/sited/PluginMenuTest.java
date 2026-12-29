package dev.sited;

import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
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
    @Mock private net.runelite.client.config.ConfigManager settings;
    @InjectMocks private SitedPlugin plugin;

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
        GameObject star = mock(GameObject.class);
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
        when(entry.getIdentifier()).thenReturn(ObjectID.STAR_SIZE_SIX_STAR);
        when(view.isTopLevel()).thenReturn(true);
        when(view.getScene()).thenReturn(scene);
        when(scene.getTiles()).thenReturn(new Tile[][][]{{{tile}}});
        when(tile.getGameObjects()).thenReturn(new GameObject[]{star});
        when(star.getId()).thenReturn(ObjectID.STAR_SIZE_SIX_STAR);
        when(star.getWorldLocation()).thenReturn(new net.runelite.api.coords.WorldPoint(3093, 3244, 0));

        SwingUtilities.invokeAndWait(plugin::startUp);
        verify(overlays).add(any(SightingOverlay.class));
        try
        {
            plugin.onMenuOpened(event);
            verify(added).setOption("Share sighting");
            verifyNoInteractions(chat);
            verify(config, never()).server();
        }
        finally
        {
            SwingUtilities.invokeAndWait(plugin::shutDown);
            verify(overlays).remove(any(SightingOverlay.class));
        }
    }

    @Test
    public void playtestConsentDoesNotConnectToReleaseServer() throws Exception
    {
        when(settings.getConfiguration("sited", "server")).thenReturn(SitedConfig.PLAYTEST);
        when(config.enabled()).thenReturn(true, false);
        SwingUtilities.invokeAndWait(plugin::startUp);
        try
        {
            verify(settings).setConfiguration("sited", "enabled", false);
            verify(settings).unsetConfiguration("sited", "server");
            verify(config, never()).server();
        }
        finally { SwingUtilities.invokeAndWait(plugin::shutDown); }
    }
}
