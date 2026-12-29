package dev.sited;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import okhttp3.OkHttpClient;
import static org.junit.Assert.*;

// Exercises the packaged plugin against a real local Durable Object. Never use the public service.
public final class WorkerSmoke
{
    private static final class Viewer
    {
        private final Feed feed;
        private final int world;
        private final List<String> chat = new ArrayList<>();
        private final List<String> banners = new ArrayList<>();
        private final ChatAlerts alerts = new ChatAlerts(chat::add, (row, n) -> banners.add(row.title()));
        private final BlockingQueue<Sighting[]> snapshots = new LinkedBlockingQueue<>();

        Viewer(OkHttpClient client, int world)
        {
            feed = new Feed(client, new Gson(), "http://127.0.0.1:18792");
            this.world = world;
        }

        void listen()
        {
            feed.listen(rows -> {
                alerts.accept(rows, world, ChatAlerts.Mode.ALL_WORLDS);
                snapshots.add(rows);
            }, () -> snapshots.add(new Sighting[0]));
        }

        Sighting[] next() throws InterruptedException
        {
            Sighting[] rows = snapshots.poll(10, TimeUnit.SECONDS);
            assertNotNull("No Worker snapshot. Start Wrangler with --test-scheduled and run the Node smoke test.", rows);
            return rows;
        }
    }

    public static void main(String[] args) throws Exception
    {
        OkHttpClient http = new OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).build();
        Viewer sender = new Viewer(http, 420);
        Viewer receiver = new Viewer(http, 330);
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String area = "g" + rng.nextInt(20, 80) + "-" + rng.nextInt(70, 100) + "-0";
        Sighting report = new Sighting("dragon", 420, area, "near", 0);
        try
        {
            SwingUtilities.invokeAndWait(() -> { sender.listen(); receiver.listen(); });
            sender.next();
            receiver.next();
            CompletableFuture<Integer> response = new CompletableFuture<>();
            SwingUtilities.invokeAndWait(() -> {
                sender.alerts.posted(report);
                sender.feed.share(report, response::complete);
            });
            assertEquals(Integer.valueOf(201), response.get(10, TimeUnit.SECONDS));
            Sighting[] received = receiver.next();
            assertTrue(received.length > 0);
            assertEquals(area, received[0].area);
            assertNotNull(received[0].id);
            assertEquals(received[0].id, sender.next()[0].id);
            assertEquals(1, receiver.chat.size());
            assertTrue(receiver.chat.get(0).contains("W420 · Dragon impling"));
            assertEquals(List.of("Dragon impling"), receiver.banners);
            assertTrue(sender.chat.isEmpty() && sender.banners.isEmpty());

            SwingUtilities.invokeAndWait(receiver.feed::stop);
            CompletableFuture<Sighting[]> fallback = new CompletableFuture<>();
            SwingUtilities.invokeAndWait(() -> receiver.feed.read(fallback::complete));
            assertEquals(received[0].id, fallback.get(10, TimeUnit.SECONDS)[0].id);
            CompletableFuture<Boolean> unchanged = new CompletableFuture<>();
            SwingUtilities.invokeAndWait(() -> receiver.feed.poll(rows -> unchanged.complete(false),
                () -> unchanged.complete(true)));
            assertTrue(unchanged.get(10, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(receiver::listen);
            assertEquals(received[0].id, receiver.next()[0].id);
            assertEquals(1, receiver.chat.size());
            assertEquals(1, receiver.banners.size());
            System.out.println("Local W420 to W330: one chat line and banner, no self-alert, HTTP 304 and quiet reconnect.");
        }
        finally
        {
            SwingUtilities.invokeAndWait(() -> { sender.feed.close(); receiver.feed.close(); });
            http.connectionPool().evictAll();
            http.dispatcher().executorService().shutdownNow();
        }
    }
}
