package dev.sited;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextInput;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.messages.PartyChatMessage;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PetJournalTest
{
    private static final String FOLLOW = "You have a funny feeling like you're being followed.";
    private static final String DUPLICATE = "You have a funny feeling like you would have been followed.";
    private static final String KC = "Your <col=ff0000>Kraken</col> kill count is: <col=ff0000>1,273</col>.";
    private static final String LOG = "New item added to your collection log: <col=ff9040>Pet kraken</col>";
    private final Client client = mock(Client.class);
    private final ConfigManager config = mock(ConfigManager.class);
    private final ChatboxPanelManager box = mock(ChatboxPanelManager.class);
    private final PartyService party = mock(PartyService.class);
    private final List<String> lines = new ArrayList<>();
    private final List<PetInfo> cards = new ArrayList<>();
    private final PetJournal journal = new PetJournal(client, config, box, party, Runnable::run, lines::add, cards::add);
    private final NPC kraken = mock(NPC.class);
    private final Player player = mock(Player.class);
    private final PetInfo pet = new PetInfo(NpcID.KRAKEN_PET, "Kraken", "Example", kraken, 0, true);
    private final Map<String, String> storage = new HashMap<>();
    private String profile = "one";
    private int tick = 10;

    @Before
    public void setup()
    {
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getTickCount()).thenAnswer(i -> tick);
        when(client.getLocalPlayer()).thenReturn(player);
        when(player.getName()).thenReturn("Example");
        when(kraken.getId()).thenReturn(NpcID.KRAKEN_PET);
        when(kraken.getName()).thenReturn("Kraken");
        when(config.getRSProfileKey()).thenAnswer(i -> profile);
        when(config.getRSProfileConfiguration(eq("sightedpets"), anyString())).thenAnswer(i ->
            storage.get(profile + i.getArgument(1)));
        doAnswer(i -> storage.put(profile + i.getArgument(1), i.getArgument(2)))
            .when(config).setRSProfileConfiguration(eq("sightedpets"), anyString(), anyString());
        doAnswer(i -> storage.remove(profile + i.getArgument(1)))
            .when(config).unsetRSProfileConfiguration(eq("sightedpets"), anyString());
    }

    private void message(String value, ChatMessageType type)
    {
        ChatMessage event = new ChatMessage();
        event.setType(type);
        event.setMessage(value);
        journal.message(event);
    }

    private void game(String value) { message(value, ChatMessageType.GAMEMESSAGE); }
    private void advance(int n)
    {
        for (int i = 0; i < n; i++) { tick++; journal.tick(null); }
    }

    @Test
    public void logAndKcInEitherOrderWithNoFollower()
    {
        game(LOG);
        advance(1);
        message(KC, ChatMessageType.SPAM);
        advance(4);
        assertEquals(1273, journal.load(pet).attempts);
        assertTrue(journal.load(pet).captured);
        assertEquals(1, lines.size());
        game("Your Kraken kill count is: 2,000.");
        game(LOG);
        advance(4);
        assertEquals(1273, journal.load(pet).attempts);
        profile = "two";
        assertEquals(0, journal.load(pet).attempts);
        game(KC);
        game(LOG);
        advance(4);
        assertEquals(1273, journal.load(pet).attempts);
        verifyNoInteractions(party);
    }

    @Test
    public void firstWriteCanCreateARuneLiteCharacterProfile()
    {
        profile = null;
        doAnswer(i -> {
            profile = "new";
            storage.put(profile + i.getArgument(1), i.getArgument(2));
            return null;
        }).when(config).setRSProfileConfiguration(eq("sightedpets"), anyString(), anyString());
        game(LOG);
        game(KC);
        advance(4);
        assertEquals(1273, journal.load(pet).attempts);
    }

    @Test
    public void supportsCompletionCountsAndForgetsPendingSignalsOnLogout()
    {
        game("Your completion count for The Corrupted Gauntlet is: 48.");
        journal.reset();
        game("New item added to your collection log: Youngllef");
        advance(6);
        assertTrue(storage.isEmpty());
        game("Your completion count for The Corrupted Gauntlet is: 49.");
        game("New item added to your collection log: Youngllef");
        advance(3);
        assertEquals(49, new PetRecords(config).get(8737).count);
    }

    @Test
    public void newFollowerAndFirstPetNotificationCaptureWithoutLog()
    {
        game(KC);
        game(FOLLOW);
        advance(1);
        when(client.getFollower()).thenReturn(kraken);
        advance(2);
        assertTrue(journal.load(pet).captured);
        assertEquals(1273, new PetRecords(config).get(6656).count);
        assertNull(new PetRecords(config).get(6635));
    }

    @Test
    public void rejectsStaleConflictingSpoofedAndDuplicateSignals()
    {
        game(KC);
        advance(6);
        game(LOG);
        advance(6);
        game(KC);
        game("New item added to your collection log: Baby mole");
        advance(6);
        game(KC);
        game(LOG);
        game(DUPLICATE);
        advance(6);
        game(KC);
        game("Your Kraken kill count is: 1,274.");
        game(LOG);
        advance(6);
        game(KC);
        message(LOG, ChatMessageType.PUBLICCHAT);
        advance(6);
        game(KC);
        game(FOLLOW);
        advance(6);
        game(KC);
        profile = "two";
        game(LOG);
        advance(6);
        assertTrue(storage.isEmpty());
        assertTrue(lines.isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void privateEntryPersistsWithoutSendingAndChecksOwnerBeforeSaving()
    {
        when(client.getFollower()).thenReturn(kraken);
        ChatboxTextInput input = mock(ChatboxTextInput.class, RETURNS_SELF);
        when(box.openTextInput(anyString())).thenReturn(input);
        journal.act(journal.load(pet), PetCard.Action.EDIT, () -> true);
        ArgumentCaptor<Consumer<String>> done = ArgumentCaptor.forClass(Consumer.class);
        verify(input).onDone(done.capture());
        done.getValue().accept("0");
        assertTrue(storage.isEmpty());
        done.getValue().accept("1,234");
        assertEquals(1234, cards.get(0).attempts);
        assertFalse(cards.get(0).captured);
        assertEquals(1234, new PetRecords(config).get(pet.id).count);
        game(KC);
        game(LOG);
        advance(4);
        assertEquals(1234, journal.load(pet).attempts);
        profile = "two";
        done.getValue().accept("123");
        assertNull(new PetRecords(config).get(pet.id));
        profile = "one";
        new PetRecords(config).clear(pet.id);
        assertNull(new PetRecords(config).get(pet.id));
        verifyNoInteractions(party);
    }

    @Test
    public void shareIsOneExplicitPartyMessageAndRequiresTheSameFollower()
    {
        PartyMember local = mock(PartyMember.class);
        when(client.getFollower()).thenReturn(kraken);
        when(party.getLocalMember()).thenReturn(local);
        when(local.isLoggedIn()).thenReturn(true);
        when(local.getDisplayName()).thenReturn("Example");
        new PetRecords(config).save(pet.id, new PetRecords.Entry(1273, false));
        PetInfo saved = journal.load(pet);
        journal.act(saved, PetCard.Action.PARTY, () -> true);
        verify(party, never()).send(any());
        when(party.isInParty()).thenReturn(true);
        journal.act(saved, PetCard.Action.PARTY, () -> true);
        when(client.getFollower()).thenReturn(null);
        journal.act(saved, PetCard.Action.PARTY, () -> true);
        ArgumentCaptor<PartyChatMessage> message = ArgumentCaptor.forClass(PartyChatMessage.class);
        verify(party).send(message.capture());
        assertEquals("Sighted - Kraken - 1,273 attempts (entered)", message.getValue().getValue());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void partyReceiptMatchesSenderAndVisiblePetOnly()
    {
        PartyMember remote = mock(PartyMember.class);
        when(party.isInParty()).thenReturn(true);
        when(party.getMemberById(42L)).thenReturn(remote);
        when(remote.isLoggedIn()).thenReturn(true);
        when(remote.getDisplayName()).thenReturn("Example");
        when(kraken.getInteracting()).thenReturn(player);
        WorldView view = mock(WorldView.class);
        when(client.getTopLevelWorldView()).thenReturn(view);
        IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
        when(npcs.iterator()).thenAnswer(i -> List.of(kraken).iterator());
        doReturn(npcs).when(view).npcs();
        PetReports reports = new PetReports();
        PetRecords.Entry record = new PetRecords.Entry(1273, true);
        PartyChatMessage message = new PartyChatMessage(record.message("Kraken"));
        message.setMemberId(42L);
        assertSame(kraken, journal.receive(message, reports));
        assertEquals(1273, reports.count(kraken, "Example"));
        PartyChatMessage wrong = new PartyChatMessage(record.message("Baby mole"));
        wrong.setMemberId(42L);
        assertNull(journal.receive(wrong, reports));
        when(remote.getDisplayName()).thenReturn("Stranger");
        assertNull(journal.receive(message, reports));
        assertTrue(storage.isEmpty());
    }
}
