package dev.sited;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.BiConsumer;

public final class ChatAlerts
{
    public enum Mode
    {
        ALL_WORLDS, MY_WORLD, RARE_ONLY, OFF
    }

    private final Consumer<String> output;
    private final BiConsumer<Sighting, Integer> incoming;
    private Set<String> previous;
    private long window;
    private int shown;
    private boolean summarized;
    private final Map<String, Long> posted = new HashMap<>();

    ChatAlerts(Consumer<String> output, BiConsumer<Sighting, Integer> incoming)
    {
        this.output = output;
        this.incoming = incoming;
    }

    private static String key(Sighting row) { return row.kind + "/" + row.world + "/" + row.area; }

    static String describe(Sighting row)
    {
        return "W" + row.world + " · " + row.title() + " · " + row.location();
    }

    static Sighting example()
    {
        return new Sighting("dragon", 420, "draynor", "E", 0);
    }

    static String sample() { return "[Sample only] " + describe(example()); }

    void reset()
    {
        previous = null;
        window = 0;
        shown = 0;
        summarized = false;
        posted.clear();
    }

    void unchanged(Sighting[] cached, int world, Mode mode)
    {
        // After logout a 304 can be our first snapshot. Restore the quiet baseline once.
        if (previous == null && cached != null) accept(cached, world, mode);
    }

    void posted(Sighting row)
    {
        // An older GET can finish between the click and the POST response.
        posted.put(key(row), System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(row.lifetime()));
    }

    void accept(Sighting[] rows, int world, Mode mode)
    {
        if (world <= 0 || mode == Mode.OFF)
        {
            reset();
            return;
        }
        Set<String> current = new HashSet<>();
        long now = System.nanoTime();
        posted.values().removeIf(until -> now - until >= 0);
        if (window == 0 || now - window >= TimeUnit.SECONDS.toNanos(10))
        {
            window = now;
            shown = 0;
            summarized = false;
        }
        int hits = 0;
        int muted = 0;
        Sighting first = null;
        for (Sighting row : rows)
        {
            if (row.ageMs >= row.lifetime()) continue;
            String key = key(row);
            String identifier = row.id == null ? key : row.id;
            if (!current.add(identifier) || previous == null || previous.contains(identifier) || posted.containsKey(key)) continue;
            if (mode == Mode.MY_WORLD && row.world != world) continue;
            if (mode == Mode.RARE_ONLY && row.kind.contains(":")) continue;
            if (shown >= 3) { muted++; continue; }
            shown++;
            if (first == null) first = row;
            hits++;
            output.accept(describe(row) + " · " + row.ageMs / 1000 + "s ago");
        }
        if (muted > 0 && !summarized)
        {
            summarized = true;
            output.accept(muted + " more reports in Sighted. Open the panel for updates.");
        }
        if (first != null) incoming.accept(first, hits + muted - 1);
        previous = current;
        for (Sighting row : rows) posted.remove(key(row));
    }
}
