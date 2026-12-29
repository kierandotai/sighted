package dev.sited;

import com.google.gson.Gson;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class FeedTest
{
    @Test
    public void noPlaintextRemoteOrEmbeddedCredentials()
    {
        OkHttpClient http = new OkHttpClient();
        for (String url : new String[]{"http://example.org", "https://u:p@example.org", "https://example.org/a"})
            assertThrows(IllegalArgumentException.class, () -> new Feed(http, new Gson(), url));
    }

    private int pet(Feed client, PetSharing.Request request) throws Exception
    {
        CompletableFuture<Integer> result = new CompletableFuture<>();
        SwingUtilities.invokeAndWait(() -> client.pet(request, result::complete));
        return result.get(7, TimeUnit.SECONDS);
    }

    @Test
    public void twoIndependentClientsShareInspectAndRemoveWithoutChat() throws Exception
    {
        String port = System.getenv("SITED_TEST_PORT");
        assumeTrue(port != null && port.matches("[0-9]+"));
        String origin = "http://127.0.0.1:" + port;
        Feed owner = new Feed(new OkHttpClient(), new Gson(), origin);
        Feed viewer = new Feed(new OkHttpClient(), new Gson(), origin);
        try
        {
            String id = PetSharing.id("Test owner", 8729);
            String token = "a".repeat(64);
            PetInfo pet = new PetInfo(8737, "Youngllef", "Test_owner", null, 0, false);
            assertEquals(0, pet(viewer, PetSharing.lookup(pet)));
            assertEquals(123, pet(owner, new PetSharing.Request("share", id, token, 123)));
            assertEquals(-1, pet(viewer, new PetSharing.Request("share", id, "b".repeat(64), 456)));
            assertEquals(123, pet(viewer, PetSharing.lookup(pet)));
            assertEquals(0, pet(owner, new PetSharing.Request("remove", id, token, null)));
            assertEquals(0, pet(viewer, PetSharing.lookup(pet)));
        }
        finally { SwingUtilities.invokeAndWait(() -> { owner.close(); viewer.close(); }); }
    }

    @Test
    public void twoClientsAgainstLocalFeed() throws Exception
    {
        String port = System.getenv("SITED_TEST_PORT");
        assumeTrue(port != null && port.matches("[0-9]+"));
        String origin = "http://127.0.0.1:" + port;
        Feed first = new Feed(new OkHttpClient(), new Gson(), origin);
        Feed second = new Feed(new OkHttpClient(), new Gson(), origin);
        Sighting dragon = Sighting.locate(true, NpcID.II_IMPLING_TYPE_10, 420, new WorldPoint(3113, 3244, 0));
        CompletableFuture<Integer> post = new CompletableFuture<>();
        CompletableFuture<Sighting[]> get = new CompletableFuture<>();
        CompletableFuture<Integer> again = new CompletableFuture<>();
        try
        {
            SwingUtilities.invokeAndWait(() -> first.share(dragon, post::complete));
            assertEquals(Integer.valueOf(201), post.get(7, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> second.read(get::complete));
            Sighting[] rows = get.get(7, TimeUnit.SECONDS);
            assertEquals(1, rows.length);
            assertEquals("Dragon impling", rows[0].title());
            assertEquals(420, rows[0].world);
            assertEquals("E of Draynor bank", rows[0].location());
            SwingUtilities.invokeAndWait(() -> second.share(dragon, again::complete));
            assertEquals(Integer.valueOf(200), again.get(7, TimeUnit.SECONDS));
        }
        finally
        {
            SwingUtilities.invokeAndWait(() -> { first.close(); second.close(); });
        }
    }
}
