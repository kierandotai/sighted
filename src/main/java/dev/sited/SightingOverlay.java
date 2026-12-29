package dev.sited;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class SightingOverlay extends Overlay
{
    static final int DURATION = 4800;
    static final int WIDTH = 260;
    static final int HEIGHT = 62;
    private static final Color GOLD = new Color(0xffd483);
    private static final Color MINT = new Color(0x92efd1);
    private final LongSupplier clock;
    private volatile Notice current;

    SightingOverlay(SitedPlugin plugin)
    {
        this(plugin, () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
    }

    SightingOverlay(SitedPlugin plugin, LongSupplier clock)
    {
        super(plugin);
        this.clock = clock;
        setPosition(OverlayPosition.TOP_LEFT);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(PRIORITY_LOW);
    }

    private static final class Notice
    {
        final long start;
        final int duration;
        final boolean animated;
        final BufferedImage card;
        final BufferedImage[] frames;

        Notice(Sighting row, int extra, boolean sample, boolean animated, long start)
        {
            this.start = start;
            this.animated = animated;
            duration = row.ageMs == null ? DURATION : (int) Math.min(DURATION, row.lifetime() - row.ageMs);
            card = card(row, extra, sample);
            frames = SightingArt.frames(row.kind);
        }
    }

    void show(Sighting row, int extra, boolean sample, SitedConfig.Banner mode)
    {
        current = mode == SitedConfig.Banner.OFF ? null :
            new Notice(row, extra, sample, mode == SitedConfig.Banner.ANIMATED, clock.getAsLong());
    }

    void clear() { current = null; }

    private static String fit(Graphics2D g, String text, int width)
    {
        FontMetrics metrics = g.getFontMetrics();
        if (metrics.stringWidth(text) <= width) return text;
        int n = text.length();
        while (n > 0 && metrics.stringWidth(text.substring(0, n) + "…") > width) n--;
        return text.substring(0, n) + "…";
    }

    private static BufferedImage card(Sighting row, int extra, boolean sample)
    {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x10131c));
        g.fillRoundRect(0, 1, WIDTH, 60, 12, 12);
        g.setColor(new Color(0x997448));
        g.drawRoundRect(1, 2, WIDTH - 3, 56, 10, 10);
        g.setPaint(new GradientPaint(3, 0, new Color(0x47372c), 160, 50, new Color(0x1e2330)));
        g.fillRoundRect(2, 3, WIDTH - 4, 55, 9, 9);
        g.setColor(new Color(0x1c1b22));
        g.fillOval(6, 7, 47, 47);
        g.setColor(new Color(0x80623e));
        g.drawOval(6, 7, 47, 47);
        g.setFont(new Font("Dialog", Font.BOLD, 14));
        String badge = sample ? "TEST" : extra > 0 ? "+" + extra : "";
        int room = badge.isEmpty() ? WIDTH - 71 : WIDTH - 121;
        g.setColor(GOLD);
        g.drawString(fit(g, row.title(), room), 61, 26);
        if (!badge.isEmpty())
        {
            g.setFont(new Font("Dialog", Font.BOLD, 10));
            g.setColor(new Color(0x494138));
            g.fillRoundRect(209, 12, 41, 17, 5, 5);
            g.setColor(GOLD);
            g.drawString(badge, 229 - g.getFontMetrics().stringWidth(badge) / 2, 24);
        }
        g.setColor(MINT);
        g.setFont(new Font("Dialog", Font.BOLD, 12));
        g.drawString("W" + row.world, 61, 45);
        g.setColor(new Color(0xf2ede2));
        g.setFont(new Font("Dialog", Font.PLAIN, 12));
        g.drawString(fit(g, row.location(), WIDTH - 118), 108, 45);
        g.dispose();
        return image;
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        Notice notice = current;
        if (notice == null) return null;
        long age = clock.getAsLong() - notice.start;
        if (age < 0 || age >= notice.duration) return null;
        Graphics2D g = (Graphics2D) graphics.create();
        g.clipRect(0, 0, WIDTH, HEIGHT);
        boolean animate = notice.animated && notice.duration >= 1600;
        if (animate)
        {
            float opacity = Math.min(1f, Math.min(age / 110f, (notice.duration - age) / 420f));
            g.setComposite(AlphaComposite.SrcOver.derive(opacity));
        }

        double flight = animate ? Math.min(1, age / 930.0) : 1;
        double remaining = 1 - flight;
        int x = 5 + (int) Math.round(206 * remaining * remaining);
        int y = 7 - (int) Math.round(7 * Math.sin(2 * Math.PI * flight));
        if (animate && flight == 1) y -= (int) Math.round(1.5 * Math.sin((age - 930) / 230.0));

        // The messenger leads the reveal. Keep the entire flight inside our allocated overlay.
        int reveal = animate ? (int) Math.min(WIDTH, Math.max(0, (age - 710) * WIDTH / 480)) : WIDTH;
        if (reveal > 0) g.drawImage(notice.card, 0, 0, reveal, HEIGHT, 0, 0, reveal, HEIGHT, null);
        if (flight < 1)
        {
            for (int i = 1; i <= 5; i++)
            {
                int sx = x + 43 + 11 * i;
                int sy = y + 24 + (int) (6 * Math.sin(age / 70.0 + i));
                if (sx > WIDTH - 4 || sx < reveal) continue;
                int radius = i % 3 + 1;
                g.setColor(i % 2 == 0 ? MINT : GOLD);
                g.fillRect(sx - radius, sy, 2 * radius + 1, 1);
                g.fillRect(sx, sy - radius, 1, 2 * radius + 1);
            }
        }
        int frame = 0;
        if (animate && notice.frames.length > 1)
        {
            int beat = (int) (age / (flight < 1 ? 65 : 130) % 4);
            frame = beat == 3 ? 1 : beat;
        }
        g.rotate(-0.35 * Math.sin(Math.PI * flight), x + 24, y + 24);
        g.drawImage(notice.frames[frame], x, y, null);
        g.dispose();
        return new Dimension(WIDTH, HEIGHT);
    }
}
