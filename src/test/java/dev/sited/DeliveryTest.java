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
    private final Sighting[] empty = new Sighting[0];
    private final Delivery delivery = new Delivery(this, rows -> received++);

    @Override public boolean live() { return live; }
    @Override public void listen(Consumer<Sighting[]> receive, Runnable lost)
    {
        streams++;
        push = receive;
        disconnect = lost;
    }
    @Override public void read(Consumer<Sighting[]> done) { polls++; reply = done; }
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
}
