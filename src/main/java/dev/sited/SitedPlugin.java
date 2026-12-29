package dev.sited;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.util.Arrays;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.ChatMessageType;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.MenuOpened;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import okhttp3.OkHttpClient;

@PluginDescriptor(name = "Sighted", description = "Share rare implings, stars and valuable loot. Inspect pets locally.",
    tags = {"implings", "stars", "sightings"})
public final class SitedPlugin extends Plugin
{
    @Inject private Client client;
    @Inject private ItemManager prices;
    @Inject private ClientThread clientThread;
    @Inject private ChatMessageManager messages;
    @Inject private ChatboxPanelManager chatbox;
    @Inject private ConfigManager settings;
    @Inject private SitedConfig config;
    @Inject private ClientToolbar toolbar;
    @Inject private OverlayManager overlays;
    private final SightingOverlay banner = new SightingOverlay(this);
    @Inject private OkHttpClient http;
    @Inject private Gson gson;

    private NavigationButton navigation;
    private volatile SitedPanel panel;
    private volatile Feed feed;
    private volatile String connectedOrigin;
    private volatile int world;

    @Provides
    SitedConfig config(ConfigManager manager) { return manager.getConfig(SitedConfig.class); }

    @Override
    protected void startUp()
    {
        // Never carry consent from the playtest to a new third-party origin.
        if (settings.getConfiguration("sited", "releaseOrigin") == null)
        {
            String saved = settings.getConfiguration("sited", "server");
            if (saved == null || SitedConfig.PLAYTEST.equals(saved.trim()))
            {
                if (config.enabled()) settings.setConfiguration("sited", "enabled", false);
                if (saved != null) settings.unsetConfiguration("sited", "server");
            }
            settings.setConfiguration("sited", "releaseOrigin", true);
        }
        panel = new SitedPanel(() -> world, (rows, done) -> clientThread.invokeLater(() -> {
            Sighting[] named = Arrays.stream(rows).filter(row -> row.resolve(client, prices)).toArray(Sighting[]::new);
            SwingUtilities.invokeLater(() -> done.accept(named));
        }), this::chat, (row, extra) -> {
            if (world > 0) banner.show(row, extra, false, config.banner());
        });
        if (client.getGameState() == GameState.LOGGED_IN) world = client.getWorld();
        overlays.add(banner);
        navigation = NavigationButton.builder().tooltip("Sighted").icon(SitedPanel.icon()).panel(panel).build();
        toolbar.addNavigation(navigation);
        configure();
        org.slf4j.LoggerFactory.getLogger(SitedPlugin.class).info("Sighted ready, feed {}",
            feed == null ? "off" : SitedConfig.LIVE.equals(connectedOrigin) ? "live" : "custom");
    }

    @Override
    protected void shutDown()
    {
        overlays.remove(banner);
        banner.clear();
        Feed old = feed;
        feed = null;
        connectedOrigin = null;
        if (old != null) old.close();
        panel.reset(null, "Feed disabled", ChatAlerts.Mode.OFF);
        toolbar.removeNavigation(navigation);
        panel = null;
        world = 0;
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (panel == null || !"sited".equals(event.getGroup())) return;
        if ("banner".equals(event.getKey())) banner.clear();
        else SwingUtilities.invokeLater(this::configure);
    }

    private void configure()
    {
        if (panel == null) return;
        banner.clear();
        Feed old = feed;
        feed = null;
        if (old != null) old.close();
        connectedOrigin = null;
        String status = "Type ::sightedfeed to connect.";
        if (config.enabled())
        {
            try
            {
                String server = config.server().trim();
                feed = new Feed(http, gson, server);
                connectedOrigin = server;
            }
            catch (IllegalArgumentException ex) { status = "Check the feed server address."; }
        }
        panel.reset(feed, status, config.alerts());
    }

    private void join(SitedPanel current, Runnable next, boolean sharing)
    {
        if (current != panel || client.getGameState() != GameState.LOGGED_IN) return;
        if (chatbox.getCurrentInput() != null)
        {
            chat("Close the current chat prompt and try again.");
            return;
        }
        int here = client.getWorld();
        chat(SitedConfig.WARNING);
        chat("Sighted uses temporary network hashes for rate limits and flags. Right-click a feed entry to flag it.");
        chat("Shares publish target, world, approximate location and tier. Loot includes quantity, value and time left.");
        chatbox.openTextMenuInput("Join Sighted? Public reports. Server sees your IP.")
            .option(sharing ? "Enable live feed and share this sighting" : "Enable live feed", () -> {
                if (panel != current || here != client.getWorld() || client.getGameState() != GameState.LOGGED_IN) return;
                settings.setConfiguration("sited", "server", SitedConfig.LIVE);
                settings.setConfiguration("sited", "enabled", true);
                chat("Live feed enabled. Type ::sightedfeed for recent sightings.");
                next.run();
            })
            .option("Cancel", () -> chat("Cancelled. Nothing shared."))
            .build();
    }

    private void chat(String message)
    {
        messages.queue(QueuedMessage.builder().type(ChatMessageType.CONSOLE)
            .value("[Sighted] " + message).build());
    }

    @Subscribe
    public void onCommandExecuted(CommandExecuted event)
    {
        String command = event.getCommand();
        if ("sighted".equalsIgnoreCase(command) || "sited".equalsIgnoreCase(command))
        {
            chat(ChatAlerts.sample());
            banner.show(ChatAlerts.example(), 0, true, config.banner());
        }
        else if ("sightedfeed".equalsIgnoreCase(command) || "sitedfeed".equalsIgnoreCase(command))
        {
            SitedPanel current = panel;
            if (current == null) return;
            Runnable read = () -> SwingUtilities.invokeLater(() -> {
                if (panel == current) current.recent();
            });
            if (feed == null) join(current, read, false);
            else read.run();
        }
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged e)
    {
        if (e.getGameState() == GameState.LOGGED_IN) world = client.getWorld();
        else if (e.getGameState() != GameState.LOADING)
        {
            world = 0;
            banner.clear();
            SitedPanel current = panel;
            if (current != null) SwingUtilities.invokeLater(current::hidePet);
        }
    }

    @Subscribe
    public void onGameTick(net.runelite.api.events.GameTick tick)
    {
        world = client.getGameState() == GameState.LOGGED_IN ? client.getWorld() : 0;
    }

    @Subscribe
    public void onMenuOpened(MenuOpened event)
    {
        SitedPanel current = panel;
        if (current == null) return;
        new PetMenu(client, info -> SwingUtilities.invokeLater(() -> {
            if (panel != current) return;
            chat(info.name + " · " + info.guide.method + " " + info.guide.odds);
            current.showPet(info);
            if (!current.isShowing()) toolbar.openPanel(navigation);
        })).addEntries(event);
        Feed destination = feed;
        new SightingMenu(client, (initial, next) -> {
            if (panel != current || feed != destination) return;
            if (destination == null)
            {
                join(current, next, true);
                return;
            }
            if (chatbox.getCurrentInput() != null)
            {
                chat("Close the current chat prompt and try again.");
                return;
            }
            chatbox.openTextMenuInput("Share publicly on W" + initial.world + "?")
                .option("Share " + initial.title() + " · " + initial.location(), () -> {
                    if (panel == current && feed == destination) next.run();
                })
                .option("Cancel", () -> {}).build();
        }, report -> SwingUtilities.invokeLater(() -> {
            if (panel != current) return;
            if (feed == null || (destination == null ? !SitedConfig.LIVE.equals(connectedOrigin) : feed != destination))
            {
                chat("Feed changed. Nothing shared. Try again.");
                return;
            }
            current.share(report);
        }), prices).addEntries(event);
    }
}
