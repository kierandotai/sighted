package dev.sited;

import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.chatbox.ChatboxPanelManager;

// Game state, profile operations and share decisions run on the RuneLite client thread.
final class PetJournal
{
    private final Client client;
    private final ConfigManager config;
    private final PetRecords records;
    private final ChatboxPanelManager chatbox;
    private final PetSharing sharing;
    private final BiConsumer<PetSharing.Request, Consumer<Integer>> send;
    private boolean busy;
    private final Consumer<String> chat;
    private final Consumer<PetInfo> refresh;
    private final Consumer<Runnable> onClient;
    private PetDrops drops = new PetDrops();
    private String profile;

    PetJournal(Client client, ConfigManager config, ChatboxPanelManager chatbox,
        BiConsumer<PetSharing.Request, Consumer<Integer>> send,
        Consumer<Runnable> onClient, Consumer<String> chat, Consumer<PetInfo> refresh)
    {
        this.client = client;
        this.config = config;
        this.records = new PetRecords(config);
        this.chatbox = chatbox;
        this.sharing = new PetSharing(config);
        this.send = send;
        this.onClient = onClient;
        this.chat = chat;
        this.refresh = refresh;
    }

    void reset()
    {
        drops = new PetDrops();
        profile = null;
    }

    private boolean ready()
    {
        String active = config.getRSProfileKey();
        if (!java.util.Objects.equals(profile, active))
        {
            reset();
            profile = active;
        }
        return client.getGameState() == GameState.LOGGED_IN && client.getLocalPlayer() != null;
    }

    PetInfo load(PetInfo info)
    {
        if (!info.own || !ready()) return info;
        return info.withRecord(records.get(info.id)).online(sharing.shared(info), false);
    }

    void message(ChatMessage event)
    {
        if (ready()) drops.message(event, client.getTickCount());
    }

    void tick(PetInfo open)
    {
        if (!ready()) return;
        drops.tick(client.getTickCount(), client.getFollower(), (id, boss, count) -> {
            if (!records.save(id, new PetRecords.Entry(count, true))) return;
            chat.accept("Pet drop recorded · " + boss + " · " + count + " attempts. Open Pet info to share.");
            if (open != null && open.own && PetInfo.family(open.id) == id) refresh.accept(load(open));
        });
    }

    private boolean current(PetInfo pet, String original, BooleanSupplier selected)
    {
        return selected.getAsBoolean() && ready() && java.util.Objects.equals(profile, original) && pet.own &&
            pet.follower != null && client.getFollower() == pet.follower && pet.follower.getId() == pet.id &&
            pet.owner != null && pet.owner.equals(PetMenu.owner(client, pet.follower));
    }

    void act(PetInfo pet, PetCard.Action action, BooleanSupplier selected)
    {
        String original = profile;
        if (!current(pet, original, selected))
        {
            chat.accept("Open Pet info on your current follower and try again.");
            return;
        }
        PetRecords.Entry saved = records.get(pet.id);
        if ((saved == null ? 0 : saved.count) != pet.attempts || (saved != null && saved.captured != pet.captured))
        {
            refresh.accept(load(pet));
            chat.accept("Your saved count changed. Check the updated card.");
            return;
        }
        if (busy)
        {
            chat.accept("Wait for the current sharing request to finish.");
            return;
        }
        if (sharing.shared(pet))
        {
            if (action == PetCard.Action.REMOVE) publish(pet, true);
            else refresh.accept(load(pet));
            return;
        }
        if (chatbox.getCurrentInput() != null)
        {
            chat.accept("Close the current chat prompt and try again.");
            return;
        }
        if (action == PetCard.Action.SHARE && saved != null)
        {
            chat.accept(SitedConfig.WARNING);
            chat.accept("Anyone can look up this count by name and pet. Sighted receives a hash of the pair and your count.");
            chatbox.openTextMenuInput("Share " + saved.count + " attempts for " + pet.name + " publicly?")
                .option("Share on Sighted for 30 days", () -> onClient.accept(() -> {
                    if (!current(pet, original, selected) || busy) return;
                    PetRecords.Entry latest = records.get(pet.id);
                    if (latest != null && latest.count == saved.count) publish(pet, false);
                }))
                .option("Cancel", () -> {}).build();
            return;
        }
        if (action == PetCard.Action.CLEAR)
        {
            chatbox.openTextMenuInput("Clear the saved count for " + pet.name + "?")
                .option("Clear saved count", () -> onClient.accept(() -> {
                    if (!current(pet, original, selected)) return;
                    records.clear(pet.id);
                    refresh.accept(load(pet));
                    chat.accept("Saved count cleared.");
                }))
                .option("Cancel", () -> {}).build();
            return;
        }
        if (action != PetCard.Action.EDIT) return;
        chatbox.openTextInput(pet.captured ? "Enter a new count to replace the captured one" :
            "Attempts when you got " + pet.name + " (private)")
            .charValidator(c -> (c >= '0' && c <= '9') || c == ',')
            .onDone((Consumer<String>) value -> onClient.accept(() -> {
                if (!current(pet, original, selected))
                {
                    chat.accept("Pet or profile changed. Nothing saved.");
                    return;
                }
                int count = PetRecords.parse(value);
                if (count == 0)
                {
                    chat.accept("Enter a positive whole number up to 999,999,999. Nothing saved.");
                    return;
                }
                if (!records.save(pet.id, new PetRecords.Entry(count, false)))
                {
                    chat.accept("Could not save your pet count. Try again after logging in.");
                    return;
                }
                refresh.accept(load(pet));
                chat.accept("Saved " + count + " attempts for " + pet.name + ". Nothing shared.");
            })).build();
    }

    private void publish(PetInfo pet, boolean remove)
    {
        PetSharing.Request request = sharing.prepare(pet, remove);
        if (request == null)
        {
            chat.accept("Sharing state changed. Check the card and try again.");
            refresh.accept(load(pet));
            return;
        }
        String original = profile;
        busy = true;
        send.accept(request, value -> onClient.accept(() -> {
            busy = false;
            if (!ready() || !java.util.Objects.equals(original, profile)) return;
            if (value == null || (value != -1 && value != (remove ? 0 : pet.attempts)))
                chat.accept("Could not confirm the request. Choose Stop sharing to remove any public copy.");
            else if (value == -1)
            {
                sharing.forget(pet, request);
                chat.accept("Another profile already shared this name and pet. Its count was left unchanged.");
            }
            else if (remove)
            {
                sharing.forget(pet, request);
                chat.accept("Public copy removed. Your saved count is private.");
            }
            else chat.accept("Count shared for 30 days. Use Stop sharing to remove it earlier.");
            refresh.accept(load(pet));
        }));
    }
}
