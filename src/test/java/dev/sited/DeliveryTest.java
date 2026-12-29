package dev.sited;

import java.util.function.Consumer;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeliveryTest implements Delivery.Source
{
    private int streams, polls, stops, received;
    private boolean live = true;
    private Consumer<Sighting[]> push;
    private Consumer<Sighting[]> reply;
    private Runnable disconnect;
    private Runnable same;
    private int unchanged;
    private final Sighting[] empty = new Sighting[0];
    private final Delivery delivery = new Delivery(this, rows -> received++, () -> unchanged++);

    @Override public boolean live() { return live; }
    @Override public void listen(Consumer<Sighting[]> receive, Runnable lost)
    {
        streams++;
        push = receive;
        disconnect = lost;
    }
    @Override public void poll(Consumer<Sighting[]> done, Runnable onSame) { polls++; reply = done; same = onSame; }
    @Override public void stop() { stops++; }

    @Test
    public void dayOfHealthyStreamingHasOneConnectionAndNoPolls()
    {
        delivery.tick(0, true, false);
        push.accept(empty);
        for (long t = 1000; t < 86400000; t += 1000) delivery.tick(t, true, false);
        assertEquals(1, streams);
        assertEquals(0, polls);
        delivery.tick(86400000, false, false);
        assertEquals(1, stops);
        push.accept(empty);
        assertEquals(1, received);
    }

    @Test
    public void timeoutFallsBackAndLateSocketCannotOverwriteTheNewFeed()
    {
        delivery.tick(0, true, false);
        Consumer<Sighting[]> late = push;
        delivery.tick(7000, true, false);
        assertEquals(1, polls);
        delivery.tick(30000, true, false);
        assertEquals(1, polls);
        reply.accept(empty);
        delivery.tick(31000, true, false);
        assertEquals(2, streams);
        push.accept(empty);
        late.accept(empty);
        assertEquals(2, received);
        assertTrue(delivery.streaming());
    }

    @Test
    public void disconnectReconnectAndOptOut()
    {
        long start = SitedPanel.now();
        delivery.tick(start, true, false);
        push.accept(empty);
        disconnect.run();
        delivery.tick(start + 1, true, false);
        assertEquals(1, polls);
        reply.accept(empty);
        delivery.tick(start + 15000, true, false);
        assertEquals(2, streams);
        delivery.stop();
        push.accept(empty);
        assertEquals(2, received);
    }

    @Test
    public void fallbackSlowsDownOnEmptyBoardsAndStopsWhenIdle()
    {
        live = false;
        for (int t = 0; t < 86400000; t += 1000)
        {
            delivery.tick(t, true, false);
            if (reply != null) { reply.accept(empty); reply = null; }
        }
        assertEquals(0, streams);
        assertEquals(2162, polls);
        delivery.tick(86400000, false, false);
        assertEquals(2162, polls);
        delivery.tick(86400000, false, true);
        assertEquals(2163, polls);
        delivery.stop();
        reply.accept(empty);
        assertEquals(2162, received);
    }

    @Test
    public void outageDoesNotCreateATightRetryLoop()
    {
        live = false;
        for (int t = 0; t < 600000; t += 1000)
        {
            delivery.tick(t, true, false);
            if (reply != null) { reply.accept(null); reply = null; }
        }
        assertTrue(polls <= 9);
        assertTrue(polls >= 7);
    }

    @Test
    public void unchangedSnapshotsDoNotRestartAgesOrResolveItemsAgain()
    {
        live = false;
        delivery.tick(0, true, false);
        reply.accept(new Sighting[]{ChatAlerts.example()});
        delivery.tick(8000, true, false);
        same.run();
        assertEquals(1, received);
        assertEquals(1, unchanged);
        delivery.tick(15999, true, false);
        assertEquals(2, polls);
        delivery.tick(16000, true, false);
        assertEquals(3, polls);
        delivery.stop();
        same.run();
        assertEquals(1, unchanged);
    }

    @Test
    public void stableConnectionClearsBackoffAndLateEventsAreIgnored()
    {
        long now = SitedPanel.now();
        delivery.tick(now, true, false);
        disconnect.run();
        delivery.tick(now + 15000, true, false);
        push.accept(empty);
        delivery.tick(now + 80000, true, false);
        disconnect.run();
        delivery.tick(SitedPanel.now() + 15000, true, false);
        assertEquals(3, streams);
    }
}
