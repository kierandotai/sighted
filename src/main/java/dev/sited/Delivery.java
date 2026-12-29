package dev.sited;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

// Swing-thread state for one feed. A healthy stream needs no polling.
final class Delivery
{
    interface Source
    {
        boolean live();
        void listen(Consumer<Sighting[]> receive, Runnable lost);
        void read(Consumer<Sighting[]> done);
        void stop();
    }

    private final Source source;
    private final Consumer<Sighting[]> receive;
    private boolean connecting;
    private boolean streaming;
    private boolean pending;
    private long timeout;
    private long retry;
    private long poll;
    private long generation;
    private int failures;
    private int disconnects;
    private int empty;

    Delivery(Source source, Consumer<Sighting[]> receive)
    {
        this.source = source;
        this.receive = receive;
    }

    boolean streaming() { return streaming; }

    void stop()
    {
        if (streaming || connecting || pending)
        {
            generation++;
            source.stop();
            streaming = connecting = pending = false;
        }
        poll = 0;
    }

    private static long delay(int attempts)
    {
        return Math.min(120000, 10000L << Math.min(4, attempts)) +
            ThreadLocalRandom.current().nextInt(3000);
    }

    private void lost(long now)
    {
        generation++;
        source.stop();
        streaming = connecting = false;
        retry = now + delay(disconnects++);
        poll = 0;
    }

    void tick(long now, boolean watching, boolean manual)
    {
        if (!watching)
        {
            if (streaming || connecting || (pending && !manual)) stop();
            if (!manual) return;
        }
        if (streaming || pending) return;
        if (connecting)
        {
            if (now < timeout) return;
            lost(now);
        }
        long current = generation;
        if (watching && source.live() && now >= retry)
        {
            connecting = true;
            timeout = now + 7000;
            source.listen(rows -> {
                if (current != generation) return;
                connecting = false;
                streaming = true;
                failures = empty = 0;
                receive.accept(rows);
            }, () -> {
                if (current == generation) lost(SitedPanel.now());
            });
            return;
        }
        if (!manual && now < poll) return;
        pending = true;
        source.read(rows -> {
            if (current != generation) return;
            pending = false;
            if (rows == null) poll = now + delay(failures++);
            else
            {
                failures = 0;
                empty = rows.length == 0 ? Math.min(3, empty + 1) : 0;
                poll = now + (empty == 0 ? 8000 : 10000L << (empty - 1));
            }
            receive.accept(rows);
        });
    }
}
