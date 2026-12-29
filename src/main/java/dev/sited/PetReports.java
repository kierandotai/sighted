package dev.sited;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.WorldView;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.util.Text;

// Client-thread only. Remember explicit nearby replies for this spawn, never in the community feed.
final class PetReports
{
    private static final Pattern REPORT = Pattern.compile(
        "(?i)pet *(?:([0-9]{1,5}) +)?([1-9][0-9]{0,8}|[1-9][0-9]{0,2}(?:,[0-9]{3}){1,2})");
    private static final Pattern CARD = Pattern.compile(
        "(?i)Sighted - ([^<>]{1,60}) - ([0-9,]{1,11}) attempts \\((?:captured|entered)\\)");
    private final Map<NPC, Entry> recent = new IdentityHashMap<>();

    private static final class Entry
    {
        final int id;
        final String owner;
        final int count;

        Entry(int id, String owner, int count)
        {
            this.id = id;
            this.owner = owner;
            this.count = count;
        }
    }

    NPC accept(Client client, ChatMessage event)
    {
        if (event.getType() != ChatMessageType.PUBLICCHAT || event.getName() == null || event.getMessage() == null)
            return null;
        String text = event.getMessage().trim();
        if (text.regionMatches(true, 0, "Sighted - ", 0, 10)) return shared(client, event.getName(), text);
        Matcher match = REPORT.matcher(text);
        if (!match.matches()) return null;
        int legacyId = match.group(1) == null ? -1 : Integer.parseInt(match.group(1));
        return match(client, event.getName(), legacyId, null, PetRecords.parse(match.group(2)));
    }

    NPC shared(Client client, String name, String message)
    {
        if (name == null || message == null || message.length() > 120) return null;
        Matcher card = CARD.matcher(message);
        return card.matches() ? match(client, name, -1, card.group(1), PetRecords.parse(card.group(2))) : null;
    }

    private NPC match(Client client, String name, int legacyId, String pet, int count)
    {
        if (count == 0) return null;
        String speaker = Text.standardize(name);
        WorldView view = client.getTopLevelWorldView();
        if (speaker.isBlank() || view == null) return null;
        NPC found = null;
        for (NPC npc : view.npcs())
        {
            if (npc == null || (legacyId != -1 && npc.getId() != legacyId) || !PetMenu.isPet(npc)) continue;
            if (pet != null && (npc.getName() == null || !pet.equalsIgnoreCase(Text.removeTags(npc.getName())))) continue;
            String owner = PetMenu.owner(client, npc);
            if (owner == null || !speaker.equals(Text.standardize(owner))) continue;
            if (found != null) return null;
            found = npc;
        }
        if (found == null) return null;
        recent.put(found, new Entry(found.getId(), speaker, count));
        return found;
    }

    int count(NPC npc, String owner)
    {
        Entry entry = recent.get(npc);
        return entry != null && npc.getId() == entry.id && owner != null &&
            entry.owner.equals(Text.standardize(owner)) ? entry.count : 0;
    }

    void forget(NPC npc) { recent.remove(npc); }
    void clear() { recent.clear(); }
}
