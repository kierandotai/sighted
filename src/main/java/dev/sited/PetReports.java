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
        Matcher match = REPORT.matcher(event.getMessage().trim());
        if (!match.matches()) return null;
        String speaker = Text.standardize(event.getName());
        WorldView view = client.getTopLevelWorldView();
        if (speaker.isBlank() || view == null) return null;
        int legacyId = match.group(1) == null ? -1 : Integer.parseInt(match.group(1));
        NPC found = null;
        for (NPC npc : view.npcs())
        {
            if (npc == null || (legacyId != -1 && npc.getId() != legacyId) || !PetMenu.isPet(npc)) continue;
            String owner = PetMenu.owner(client, npc);
            if (owner == null || !speaker.equals(Text.standardize(owner))) continue;
            if (found != null) return null;
            found = npc;
        }
        if (found == null) return null;
        int count = Integer.parseInt(match.group(2).replace(",", ""));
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
