package dev.sited;

import java.awt.Dimension;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class Preview
{
    private static Sighting sample(String kind, int world, String area, String dir, int tier, int age)
    {
        Sighting row = new Sighting(kind, world, area, dir, tier);
        row.ageMs = age * 1000L;
        return row;
    }

    static SitedPanel panel()
    {
        SitedPanel panel = new SitedPanel(() -> 420);
        panel.display(new Sighting[]{
            sample("dragon", 420, "draynor", "E", 0, 8),
            sample("star", 330, "minew", "near", 6, 19),
            sample("lucky", 525, "seer", "SW", 0, 31),
            sample("ninja", 420, "falpark", "N", 0, 54),
            sample("star", 362, "guild", "near", 3, 134)
        }, TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
        return panel;
    }

    public static void main(String[] args) throws Exception
    {
        UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        SwingUtilities.invokeAndWait(() -> {
            if (args.length > 0 && args[0].equals("banner"))
            {
                try { renderBanner(); }
                catch (java.io.IOException e) { throw new IllegalStateException(e); }
                return;
            }
            SitedPanel panel = panel();
            if (args.length > 0)
            {
                if (args.length > 1 && args[1].equals("pet"))
                    panel.showPet(new PetInfo(net.runelite.api.gameval.NpcID.KRAKEN_PET, "Kraken", "Example",
                        null, args.length > 2 ? Integer.parseInt(args[2]) : 0, args.length > 3), ignored -> {});
                Dimension size = panel.getPreferredSize();
                panel.setSize(size);
                panel.validate();
                layout(panel);
                BufferedImage image = new BufferedImage(size.width * 2, size.height * 2, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics();
                g.scale(2, 2);
                panel.printAll(g);
                g.dispose();
                try { ImageIO.write(image, "png", new File(args[0])); }
                catch (java.io.IOException e) { throw new IllegalStateException(e); }
                return;
            }
            JFrame frame = new JFrame("Sighted · Sample reports");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(panel.getWrappedPanel());
            frame.setSize(260, 530);
            frame.setVisible(true);
        });
    }

    private static void renderBanner() throws java.io.IOException
    {
        File dir = new File("build/frames");
        java.nio.file.Files.createDirectories(dir.toPath());
        java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong();
        SightingOverlay overlay = new SightingOverlay(new SitedPlugin(), time::get);
        overlay.show(ChatAlerts.example(), 0, false, SitedConfig.Banner.ANIMATED);
        ImageIO.write(SightingArt.frames("dragon")[0], "png", new File("icon.png"));
        for (int i = 0; i < 135; i++)
        {
            time.set(i * 40L);
            BufferedImage image = new BufferedImage(600, 186, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(new Color(0x161923));
            g.fillRect(0, 0, 600, 186);
            g.scale(2, 2);
            g.translate(20, 15);
            overlay.render(g);
            g.dispose();
            ImageIO.write(image, "png", new File(dir, String.format("frame%03d.png", i)));
        }
    }

    private static void layout(java.awt.Container root)
    {
        root.doLayout();
        for (java.awt.Component child : root.getComponents())
            if (child instanceof java.awt.Container) layout((java.awt.Container) child);
    }
}
