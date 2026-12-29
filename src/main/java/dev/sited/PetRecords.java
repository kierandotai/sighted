package dev.sited;

import java.util.Locale;
import net.runelite.client.config.ConfigManager;

// Only the local character's records are persisted. Cosmetic forms share one key.
final class PetRecords
{
    private static final String GROUP = "sightedpets";
    private final ConfigManager config;

    static final class Entry
    {
        final int count;
        final boolean captured;

        Entry(int count, boolean captured)
        {
            if (count < 1 || count > 999999999) throw new IllegalArgumentException("Invalid pet count");
            this.count = count;
            this.captured = captured;
        }

        String message(String name)
        {
            return String.format(Locale.US, "Sighted - %s - %,d attempts (%s)", name, count,
                captured ? "captured" : "entered");
        }
    }

    PetRecords(ConfigManager config) { this.config = config; }

    static int parse(String text)
    {
        if (text == null || !text.trim().matches("[1-9][0-9]{0,8}|[1-9][0-9]{0,2}(,[0-9]{3}){1,2}")) return 0;
        return Integer.parseInt(text.trim().replace(",", ""));
    }

    private static String key(int id) { return "earned" + PetInfo.family(id); }

    Entry get(int id)
    {
        if (config.getRSProfileKey() == null) return null;
        String value = config.getRSProfileConfiguration(GROUP, key(id));
        if (value == null || !value.matches("[CM][1-9][0-9]{0,8}")) return null;
        return new Entry(Integer.parseInt(value.substring(1)), value.startsWith("C"));
    }

    boolean save(int id, Entry entry)
    {
        if (entry.captured && get(id) != null) return false;
        // RuneLite can create a character's profile on the first write.
        config.setRSProfileConfiguration(GROUP, key(id), (entry.captured ? "C" : "M") + entry.count);
        Entry result = get(id);
        return result != null && result.count == entry.count && result.captured == entry.captured;
    }

    void clear(int id)
    {
        if (config.getRSProfileKey() != null) config.unsetRSProfileConfiguration(GROUP, key(id));
    }
}
