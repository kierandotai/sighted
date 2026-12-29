package dev.sited;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.messages.PartyChatMessage;
import net.runelite.client.util.Text;

// Game state, profile operations and party sends run on the RuneLite client thread.
final class PetJournal
{
    private final Client client;
    private final ConfigManager config;
    private final PetRecords records;
    private final ChatboxPanelManager chatbox;
    private final PartyService party;
    private final Consumer<String> chat;
    private final Consumer<PetInfo> refresh;
    private final Consumer<Runnable> onClient;
    private PetDrops drops = new PetDrops();
    private String profile;

    PetJournal(Client client, ConfigManager config, ChatboxPanelManager chatbox, PartyService party,
        Consumer<Runnable> onClient, Consumer<String> chat, Consumer<PetInfo> refresh)
    {
        this.client = client;
        this.config = config;
        this.records = new PetRecords(config);
        this.chatbox = chatbox;
        this.party = party;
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
        return info.withRecord(records.get(info.id));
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
        if (action == PetCard.Action.PARTY || action == PetCard.Action.COPY)
        {
            if (saved == null) return;
            String text = saved.message(pet.name);
            if (action == PetCard.Action.PARTY)
            {
                PartyMember local = party.getLocalMember();
                if (!party.isInParty() || local == null || !local.isLoggedIn() || local.getDisplayName() == null ||
                    !Text.standardize(local.getDisplayName()).equals(Text.standardize(pet.owner)))
                {
                    chat.accept("Join a RuneLite party first, or choose Copy for sharing.");
                    return;
                }
                party.send(new PartyChatMessage(text));
            }
            else SwingUtilities.invokeLater(() -> {
                try
                {
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
                    chat.accept("Copied your pet count. Nothing sent.");
                }
                catch (IllegalStateException | SecurityException ex) { chat.accept("Clipboard unavailable. Try again."); }
            });
            return;
        }
        if (chatbox.getCurrentInput() != null)
        {
            chat.accept("Close the current chat prompt and try again.");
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

    NPC receive(PartyChatMessage event, PetReports reports)
    {
        if (!party.isInParty() || client.getGameState() != GameState.LOGGED_IN) return null;
        PartyMember sender = party.getMemberById(event.getMemberId());
        if (sender == null || sender == party.getLocalMember() || !sender.isLoggedIn()) return null;
        return reports.shared(client, sender.getDisplayName(), event.getValue());
    }
}
