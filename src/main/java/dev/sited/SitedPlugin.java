package dev.sited;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.util.Arrays;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.ChatMessageType;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.events.NpcDespawned;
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
import net.runelite.client.party.PartyService;
import net.runelite.client.party.messages.PartyChatMessage;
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
    @Inject private PartyService party;
    private volatile PetJournal journal;
    private final SightingOverlay banner = new SightingOverlay(this);
    private volatile PetReports petReports = new PetReports();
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
        journal = new PetJournal(client, settings, chatbox, party, clientThread::invokeLater, this::chat, updated -> {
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
        petReports = new PetReports();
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
            petReports.clear();
            journal.reset();
            SitedPanel current = panel;
            if (current != null) SwingUtilities.invokeLater(current::hidePet);
        }
    }

    @Subscribe
    public void onNpcDespawned(NpcDespawned event)
    {
        petReports.forget(event.getNpc());
    }

    @Subscribe
    public void onPartyChatMessage(PartyChatMessage event)
    {
        SitedPanel current = panel;
        if (current == null || event.getValue() == null || !event.getValue().startsWith("Sighted - ")) return;
        clientThread.invokeLater(() -> {
            if (current == panel) displayReport(current, journal.receive(event, petReports));
        });
    }

    @Subscribe
    public void onChatMessage(ChatMessage event)
    {
        SitedPanel current = panel;
        if (current == null) return;
        if (event.getType() != ChatMessageType.PUBLICCHAT)
        {
            journal.message(event);
            return;
        }
        displayReport(current, petReports.accept(client, event));
    }

    private void displayReport(SitedPanel current, NPC follower)
    {
        if (follower == null) return;
        if (follower == client.getFollower())
        {
            int ownCount = petReports.count(follower, PetMenu.owner(client, follower));
            if (ownCount > 0) chat("You reported " + ownCount + " attempts when you got your pet.");
            return;
        }
        PetInfo pet = current.activePet();
        if (pet == null || pet.follower != follower || pet.id != follower.getId()) return;
        int count = petReports.count(follower, pet.owner);
        if (count > 0) SwingUtilities.invokeLater(() -> current.report(pet, count));
    }

    @Subscribe
    public void onGameTick(net.runelite.api.events.GameTick tick)
    {
        world = client.getWorld();
        SitedPanel current = panel;
        if (current != null) journal.tick(current.activePet());
    }

    private void showPet(SitedPanel current, PetInfo info)
    {
        current.showPet(info, action -> clientThread.invokeLater(() -> {
            if (current == panel && current.activePet() == info)
                journal.act(info, action, () -> current == panel && current.activePet() == info);
        }));
    }

    @Subscribe
    public void onMenuOpened(MenuOpened event)
    {
        SitedPanel current = panel;
        if (current == null) return;
        new PetMenu(client, petReports, selected -> {
            if (panel != current) return;
            PetInfo info = journal.load(selected);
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
