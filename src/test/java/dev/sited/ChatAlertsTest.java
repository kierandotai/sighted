package dev.sited;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChatAlertsTest
{
    private final List<String> lines = new ArrayList<>();
    private final List<String> banners = new ArrayList<>();
    private final ChatAlerts alerts = new ChatAlerts(lines::add,
        (row, extra) -> banners.add(row.kind + "/" + row.world + "/" + extra));

    private Sighting row(String kind, int world)
    {
        Sighting report = new Sighting(kind, world, "draynor", "E", 0);
        report.ageMs = 1800L;
        return report;
    }

    @Test
    public void sampleIsExplicitlyLocal()
    {
        assertTrue(ChatAlerts.sample().contains("Sample only"));
        assertTrue(ChatAlerts.sample().contains("Dragon impling"));
    }

    @Test
    public void ignoresInitialBacklogRepeatsAndOwnPosts()
    {
        Sighting a = row("dragon", 420), b = row("lucky", 330), c = row("ninja", 525);
        alerts.accept(new Sighting[]{a}, 420, ChatAlerts.Mode.ALL_WORLDS);
        alerts.posted(b);
        alerts.accept(new Sighting[]{a,b,c}, 420, ChatAlerts.Mode.ALL_WORLDS);
        alerts.accept(new Sighting[]{a,b,c}, 420, ChatAlerts.Mode.ALL_WORLDS);
        assertEquals(List.of("W525 · Ninja impling · E of Draynor bank · 1s ago"), lines);
        assertEquals(List.of("ninja/525/0"), banners);
    }

    @Test
    public void emptyReadDuringShareAndExpiredRowsDoNotTriggerBanners()
    {
        Sighting own = row("dragon", 330);
        Sighting stale = row("lucky", 370);
        stale.ageMs = stale.lifetime();
        alerts.accept(new Sighting[0], 330, ChatAlerts.Mode.ALL_WORLDS);
        alerts.posted(own);
        alerts.accept(new Sighting[0], 330, ChatAlerts.Mode.ALL_WORLDS);
        alerts.accept(new Sighting[]{own, stale}, 330, ChatAlerts.Mode.ALL_WORLDS);
        alerts.accept(new Sighting[]{row("ninja", 330)}, 330, ChatAlerts.Mode.OFF);
        alerts.accept(new Sighting[]{row("dragon", 331)}, 330, ChatAlerts.Mode.ALL_WORLDS);
        assertTrue(lines.isEmpty());
        assertTrue(banners.isEmpty());
    }

    @Test
    public void unchangedFirstPollAfterLoginDoesNotSwallowTheNextAlert()
    {
        Sighting old = row("lucky", 420), fresh = row("dragon", 330);
        for (Sighting[] cached : new Sighting[][]{ {}, {old} })
        {
            lines.clear();
            banners.clear();
            alerts.reset();
            alerts.unchanged(cached, 420, ChatAlerts.Mode.ALL_WORLDS);
            assertTrue(lines.isEmpty());
            alerts.accept(cached.length == 0 ? new Sighting[]{fresh} : new Sighting[]{fresh, old},
                420, ChatAlerts.Mode.ALL_WORLDS);
            assertEquals(1, lines.size());
            assertEquals(List.of("dragon/330/0"), banners);
        }
    }

    @Test
    public void filtersAndLimitsBursts()
    {
        alerts.accept(new Sighting[0], 420, ChatAlerts.Mode.MY_WORLD);
        alerts.accept(new Sighting[]{row("dragon", 330)}, 420, ChatAlerts.Mode.MY_WORLD);
        alerts.accept(new Sighting[]{row("object:1", 420)}, 420, ChatAlerts.Mode.RARE_ONLY);
        assertTrue(lines.isEmpty());
        alerts.accept(new Sighting[]{row("dragon", 330),row("dragon", 331),row("dragon", 332),
            row("dragon", 333),row("dragon", 334)}, 420, ChatAlerts.Mode.ALL_WORLDS);
        assertEquals(4, lines.size());
        assertTrue(lines.get(3).startsWith("2 more"));
        assertEquals(List.of("dragon/330/4"), banners);
    }

    @Test
    public void separatePushesCannotFloodChatOrBanners()
    {
        alerts.accept(new Sighting[0], 420, ChatAlerts.Mode.ALL_WORLDS);
        for (int world = 301; world < 320; world++)
            alerts.accept(new Sighting[]{row("dragon", world)}, 420, ChatAlerts.Mode.ALL_WORLDS);
        assertEquals(4, lines.size());
        assertEquals(3, banners.size());
        assertTrue(lines.get(3).contains("Open the panel"));
    }
}
