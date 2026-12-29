package dev.sited;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.ChatMessageType;
import net.runelite.api.NPC;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.util.Text;

// Match local game messages in either order. Never infer a historical KC from a later kill.
final class PetDrops
{
    private static final Pattern KILL = Pattern.compile(
        "^your (?:completed |completion count for )?(.+?) (?:kill |completion |harvest )?(?:count )?is: *([0-9,]+)[.!]?$");
    private static final String COLLECTION = "new item added to your collection log: ";
    private static final Map<String, Integer> BOSSES = new HashMap<>();
    private static final Map<String, Integer> ITEMS = new HashMap<>();

    static
    {
        source(6640, "Pet kraken", "Kraken");
        source(6635, "Baby mole", "Giant Mole");
        source(8025, "Vorki", "Vorkath");
        source(2127, "Pet snakeling", "Zulrah");
        source(964, "Hellpuppy", "Cerberus");
        source(6636, "Prince black dragon", "King Black Dragon");
        source(6637, "Kalphite princess", "Kalphite Queen");
        source(6639, "Pet smoke devil", "Thermonuclear smoke devil");
        source(6626, "Pet dagannoth supreme", "Dagannoth Supreme");
        source(6627, "Pet dagannoth prime", "Dagannoth Prime");
        source(6630, "Pet dagannoth rex", "Dagannoth Rex");
        source(6631, "Pet kree'arra", "Kree'arra");
        source(6632, "Pet general graardor", "General Graardor");
        source(6633, "Pet zilyana", "Commander Zilyana");
        source(6634, "Pet k'ril tsutsaroth", "K'ril Tsutsaroth");
        source(318, "Pet dark core", "Corporeal Beast");
        source(8492, "Ikkle hydra", "Alchemical Hydra");
        source(2143, "Sraracha", "Sarachnis");
        source(425, "Skotos", "Skotizo");
        source(7890, "Noon", "Grotesque Guardians");
        source(11276, "Nexling", "Nex");
        source(12005, "Muphin", "Phantom Muspah");
        source(12153, "Wisp", "Whisperer");
        source(12154, "Butch", "Vardorvis");
        source(12155, "Baron", "Duke Sucellus");
        source(12156, "Lil'viathan", "Leviathan");
        source(13678, "Nid", "Araxxor");
        source(7219, "Scurry", "Scurrius");
        source(8183, "Little nightmare", "Nightmare", "Phosani's Nightmare");
        source(497, "Callisto cub", "Callisto", "Artio");
        source(495, "Venenatis spiderling", "Venenatis", "Spindel");
        source(5536, "Vet'ion jr.", "Vet'ion", "Calvar'ion");
        source(5547, "Scorpia's offspring", "Scorpia");
        source(2055, "Pet chaos elemental", "Chaos Elemental", "Chaos Fanatic");
        source(8731, "Smolcano", "Zalcano");
        source(8729, "Youngllef", "Gauntlet", "Corrupted Gauntlet");
        source(7519, "Olmlet", "Chambers of Xeric", "Chambers of Xeric Challenge Mode");
        source(8336, "Lil' zik", "Theatre of Blood", "Theatre of Blood Hard Mode");
        source(11652, "Tumeken's guardian", "Tombs of Amascut", "Tombs of Amascut Expert Mode", "Tombs of Amascut Entry Mode");
        source(7759, "Herbi", "Herbiboar");
        source(14033, "Huberte", "Hueycoatl");
        source(14034, "Moxi", "Amoxliatl");
        source(14203, "Yami", "Yama");
        source(14931, "Gull", "Shellbane Gryphon");
        source(10476, "Bran", "Royal Titans");
    }

    private static void source(int family, String item, String... names)
    {
        ITEMS.put(normalize(item), family);
        for (String name : names) BOSSES.put(normalize(name), family);
    }

    private static String normalize(String name)
    {
        return name.toLowerCase(Locale.ROOT).replaceFirst("^the ", "").replaceAll("[^a-z0-9]", "");
    }

    interface Capture { void save(int family, String source, int kc); }

    private int start = -1;
    private int family;
    private int count;
    private int logPet;
    private String boss;
    private boolean firstPet;
    private boolean ambiguous;
    private NPC previousFollower;
    private int newFollower;
    private int followerTick = -1;

    void message(ChatMessage event, int tick)
    {
        if (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM &&
            event.getType() != ChatMessageType.TRADE) return;
        if (event.getMessage() == null) return;
        String text = Text.removeTags(event.getMessage()).replace('\u00a0', ' ').trim();
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.startsWith("you have a funny feeling like you would have been followed"))
        {
            begin(tick);
            ambiguous = true;
        }
        else if (lower.startsWith("you have a funny feeling like you're being followed") ||
            lower.startsWith("you feel something weird sneaking into your backpack"))
        {
            begin(tick);
            firstPet = true;
        }
        else if (lower.startsWith(COLLECTION))
        {
            Integer id = ITEMS.get(normalize(lower.substring(COLLECTION.length())));
            if (id == null) return;
            begin(tick);
            if (logPet != 0 && logPet != id) ambiguous = true;
            logPet = id;
        }
        else if (lower.startsWith("your ") && (lower.contains(" count is:") || lower.startsWith("your completion count for ")))
        {
            Matcher kill = KILL.matcher(lower);
            if (!kill.matches()) return;
            Integer id = BOSSES.get(normalize(kill.group(1)));
            if (id == null) return;
            int amount = PetRecords.parse(kill.group(2));
            if (amount == 0) return;
            begin(tick);
            String name = text.substring(kill.start(1), kill.end(1));
            if (family != 0 && (family != id || count != amount || !name.equalsIgnoreCase(boss))) ambiguous = true;
            family = id;
            count = amount;
            boss = name;
        }
    }

    private void begin(int tick)
    {
        if (start != -1 && tick - start > 4) resetWindow();
        if (start == -1) start = tick;
    }

    void tick(int tick, NPC follower, Capture capture)
    {
        if (follower != previousFollower)
        {
            previousFollower = follower;
            newFollower = follower == null ? 0 : PetInfo.family(follower.getId());
            followerTick = tick;
        }
        if (start == -1 || tick - start < 2) return;
        if (tick - start > 4 || ambiguous)
        {
            resetWindow();
            return;
        }
        boolean named = logPet != 0 && logPet == family;
        boolean followed = logPet == 0 && firstPet && followerTick >= start - 1 && newFollower == family;
        if (family != 0 && (named || followed))
        {
            capture.save(family, boss, count);
            resetWindow();
        }
    }

    private void resetWindow()
    {
        start = -1;
        family = count = logPet = 0;
        firstPet = ambiguous = false;
        boss = null;
    }
}
