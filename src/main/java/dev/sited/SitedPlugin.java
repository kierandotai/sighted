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
import net.runelite.api.events.ChatMessage;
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

@PluginDescriptor(name = "Sighted", description = "Share rare implings, stars and valuable loot. Inspect pets and shared counts.",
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
    private Feed petService;
    private volatile PetJournal journal;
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
        panel = new SitedPanel(() -> world, (rows, done) -> clientThread.invokeLater(() -> {
            Sighting[] named = Arrays.stream(rows).filter(row -> row.resolve(client, prices)).toArray(Sighting[]::new);
            SwingUtilities.invokeLater(() -> done.accept(named));
        }), this::chat, (row, extra) -> {
            if (world > 0) banner.show(row, extra, false, config.banner());
        });
        SitedPanel current = panel;
        journal = new PetJournal(client, settings, chatbox, (request, done) -> SwingUtilities.invokeLater(() -> {
            if (current == panel) pets().pet(request, done);
        }), clientThread::invokeLater, this::chat, updated -> {
            PetInfo before = current.activePet();
            SwingUtilities.invokeLater(() -> {
                if (current == panel && before != null && before == current.activePet() && before.follower == updated.follower)
                    showPet(current, updated);
            });
        });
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
        if (petService != null) petService.close();
        petService = null;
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
        if (!"sited".equals(event.getGroup())) return;
        if ("petLookup".equals(event.getKey()))
        {
            SwingUtilities.invokeLater(() -> {
                if (panel == null) return;
                PetInfo pet = panel.activePet();
                if (pet != null && !pet.own && pet.owner != null && pet.lookup != config.petLookup())
                    showPet(panel, pet.online(false, config.petLookup()));
            });
        }
        else if ("banner".equals(event.getKey())) banner.clear();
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
            journal.reset();
            SitedPanel current = panel;
            if (current != null) SwingUtilities.invokeLater(current::hidePet);
        }
    }

    @Subscribe
    public void onChatMessage(ChatMessage event)
    {
        if (panel != null && event.getType() != ChatMessageType.PUBLICCHAT) journal.message(event);
    }

    @Subscribe
    public void onGameTick(net.runelite.api.events.GameTick tick)
    {
        world = client.getWorld();
        SitedPanel current = panel;
        if (current != null) journal.tick(current.activePet());
    }

    private Feed pets()
    {
        if (petService == null) petService = new Feed(http, gson, SitedConfig.LIVE);
        return petService;
    }

    private void showPet(SitedPanel current, PetInfo info)
    {
        current.showPet(info, action -> clientThread.invokeLater(() -> {
            if (current != panel || current.activePet() != info) return;
            if (info.own)
                journal.act(info, action, () -> current == panel && current.activePet() == info);
            else if (action == PetCard.Action.ENABLE && chatbox.getCurrentInput() == null)
            {
                chat(SitedConfig.WARNING);
                chatbox.openTextMenuInput("Look up shared counts when you inspect pets?")
                    .option("Enable lookups on Sighted", () -> {
                        if (current == panel && current.activePet() == info)
                            settings.setConfiguration("sited", "petLookup", true);
                    })
                    .option("Cancel", () -> {}).build();
            }
        }));
        if (!info.own && info.lookup && info.owner != null && config.petLookup())
            clientThread.invokeLater(() -> inspectCount(current, info));
    }

    private void inspectCount(SitedPanel current, PetInfo info)
    {
        boolean valid = selected(current, info);
        SwingUtilities.invokeLater(() -> {
            if (current != panel || current.activePet() != info || !config.petLookup()) return;
            if (!valid)
            {
                current.report(info, -1);
                return;
            }
            pets().pet(PetSharing.lookup(info), count ->
                clientThread.invokeLater(() -> receiveCount(current, info, count)));
        });
    }

    private void receiveCount(SitedPanel current, PetInfo info, Integer count)
    {
        int result = count != null && selected(current, info) ? count : -1;
        SwingUtilities.invokeLater(() -> {
            if (current == panel && config.petLookup()) current.report(info, result);
        });
    }

    private boolean selected(SitedPanel current, PetInfo info)
    {
        return panel == current && current.activePet() == info && client.getGameState() == GameState.LOGGED_IN &&
            client.getTopLevelWorldView() != null &&
            client.getTopLevelWorldView().npcs().byIndex(info.follower.getIndex()) == info.follower &&
            info.id == info.follower.getId() && info.owner.equals(PetMenu.owner(client, info.follower));
    }

    @Subscribe
    public void onMenuOpened(MenuOpened event)
    {
        SitedPanel current = panel;
        if (current == null) return;
        new PetMenu(client, selected -> {
            if (panel != current) return;
            PetInfo info = selected.own ? journal.load(selected) : selected.online(false, config.petLookup());
            SwingUtilities.invokeLater(() -> {
                if (panel != current) return;
                chat(info.name + " · " + info.guide.method + " " + info.guide.odds);
                if (info.attempts > 0) chat(info.countMessage(info.attempts));
                showPet(current, info);
                if (!current.isShowing()) toolbar.openPanel(navigation);
            });
        }).addEntries(event);
        Feed destination = feed;
        new SightingMenu(client, next -> {
            if (panel != current || feed != destination) return;
            if (destination == null) join(current, next, true);
            else next.run();
        }, report -> SwingUtilities.invokeLater(() -> {
            if (panel != current) return;
            if (feed == null || (destination == null ? !SitedConfig.LIVE.equals(connectedOrigin) : feed != destination))
            {
                chat("Feed changed. Nothing shared. Try again.");
                return;
            }
            current.share(report);
        }), this::chat, prices).addEntries(event);
    }
}
