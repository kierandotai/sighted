package dev.sited;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import net.runelite.client.ui.overlay.OverlayPosition;
import org.junit.Test;
import static org.junit.Assert.*;

public class SightingOverlayTest
{
    private final AtomicLong time = new AtomicLong();
    private final SightingOverlay overlay = new SightingOverlay(new SitedPlugin(), time::get);

    private int[] render(long elapsed, boolean visible)
    {
        time.set(elapsed);
        BufferedImage canvas = new BufferedImage(300, 90, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        g.translate(10, 10);
        Dimension size = overlay.render(g);
        g.dispose();
        assertEquals(visible ? new Dimension(SightingOverlay.WIDTH, SightingOverlay.HEIGHT) : null, size);
        int[] pixels = canvas.getRGB(0, 0, 300, 90, null, 0, 300);
        int count = 0;
        for (int p = 0; p < pixels.length; p++)
        {
            if (pixels[p] == 0) continue;
            int x = p % 300 - 10, y = p / 300 - 10;
            assertTrue(x >= 0 && x < SightingOverlay.WIDTH && y >= 0 && y < SightingOverlay.HEIGHT);
            count++;
        }
        assertEquals(visible, count > 0);
        return pixels;
    }

    @Test
    public void flightSettlesThenExpiresWithinTheOverlay()
    {
        assertEquals(OverlayPosition.TOP_LEFT, overlay.getPosition());
        render(0, false);
        overlay.show(ChatAlerts.example(), 0, true, SitedConfig.Banner.ANIMATED);
        int[] flight = render(180, true);
        assertFalse(Arrays.equals(flight, render(600, true)));
        int[] landed = render(1600, true);
        assertTrue(Arrays.stream(landed).filter(p -> p != 0).count() > 13000);
        assertFalse(Arrays.equals(landed, render(4620, true)));
        render(4800, false);
    }

    @Test
    public void staticOffAndShutdown()
    {
        Sighting row = new Sighting("star", 330, "draynor", "E", 5);
        overlay.show(row, 3, false, SitedConfig.Banner.STATIC);
        assertArrayEquals(render(0, true), render(4500, true));
        overlay.show(row, 0, false, SitedConfig.Banner.OFF);
        render(4600, false);
        overlay.show(row, 0, false, SitedConfig.Banner.ANIMATED);
        render(5000, true);
        overlay.clear();
        render(5100, false);
    }

    @Test
    public void bannerCannotOutliveReport()
    {
        Sighting report = ChatAlerts.example();
        report.ageMs = report.lifetime() - 900;
        overlay.show(report, 0, false, SitedConfig.Banner.ANIMATED);
        render(300, true);
        render(900, false);
    }
}
