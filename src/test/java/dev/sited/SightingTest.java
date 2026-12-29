package dev.sited;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.util.concurrent.TimeUnit;
import javax.swing.JLabel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.Test;
import static org.junit.Assert.*;

public class SightingTest
{
    private static final int DRAGON = NpcID.II_IMPLING_TYPE_10;
    private static final WorldPoint BANK = new WorldPoint(3093, 3244, 0);

    @Test
    public void reportUsesTargetLandmarkAndNoPlayerOrTile()
    {
        Sighting sighting = Sighting.locate(true, DRAGON, 420, new WorldPoint(3113, 3244, 0));
        assertEquals("E of Draynor bank", sighting.location());
        assertEquals("Dragon impling", sighting.title());
        assertEquals("{\"kind\":\"dragon\",\"world\":420,\"area\":\"draynor\",\"dir\":\"E\",\"tier\":0}",
            new Gson().toJson(sighting));
        assertEquals("Draynor bank", Sighting.locate(true, DRAGON, 420, BANK).location());
    }

    @Test
    public void excludesOtherEntitiesAndUnsupportedAreas()
    {
        assertNull(Sighting.locate(true, NpcID.II_IMPLING_TYPE_10_MAZE, 420, BANK));
        assertNull(Sighting.locate(false, DRAGON, 420, BANK));
        assertNull(Sighting.locate(true, DRAGON, 420, new WorldPoint(3100, 3522, 0)));
        assertEquals("~3088, 3248 · F1", Sighting.locate(true, DRAGON, 420, new WorldPoint(3093, 3244, 1)).location());
        assertNull(Sighting.locate(true, DRAGON, 420, new WorldPoint(1000, 1000, 0)));
        assertNull(Sighting.locate(true, DRAGON, 0, BANK));
    }

    @Test
    public void starIdsAreNotContiguous()
    {
        assertEquals(9, Sighting.locate(false, ObjectID.STAR_SIZE_NINE_STAR, 330, BANK).tier);
        assertEquals(6, Sighting.locate(false, ObjectID.STAR_SIZE_SIX_STAR, 330, BANK).tier);
        assertEquals("Crashed star · T6", Sighting.locate(false, ObjectID.STAR_SIZE_SIX_STAR, 330, BANK).title());
        assertEquals(1, Sighting.locate(false, ObjectID.STAR_SIZE_ONE_STAR, 330, BANK).tier);
        assertFalse(Sighting.isStar(ObjectID.STAR_SIZE_EIGHT_STAR + 1));
    }

    @Test
    public void reportsHaveBoundedFreshness()
    {
        Sighting row = Sighting.locate(true, DRAGON, 420, BANK);
        assertFalse(row.valid());
        row.ageMs = 89999L;
        assertTrue(row.valid());
        row.ageMs = 90000L;
        assertFalse(row.valid());
        row.ageMs = -1L;
        assertFalse(row.valid());
    }

    private JToggleButton button(Container root, String name)
    {
        for (Component child : root.getComponents())
        {
            if (child instanceof JToggleButton && name.equals(((JToggleButton) child).getText()))
                return (JToggleButton) child;
            if (child instanceof Container)
            {
                JToggleButton match = button((Container) child, name);
                if (match != null) return match;
            }
        }
        return null;
    }

    @Test
    public void crossWorldReportIsCountedWhileHiddenAndRevealedWithoutRefetching() throws Exception
    {
        SwingUtilities.invokeAndWait(() -> {
            SitedPanel panel = new SitedPanel(() -> 370);
            JToggleButton all = button(panel, "All worlds");
            JToggleButton local = button(panel, "My world");
            Sighting row = new Sighting("dragon", 330, "draynor", "E", 0);
            row.ageMs = 0L;
            long now = TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
            local.doClick(0);
            panel.display(new Sighting[]{row}, now);
            assertTrue(hasLabel(panel, "0 here  ·  1 on another world"));
            all.doClick(0);
            assertTrue(hasLabel(panel, "1 recent  ·  All worlds"));
            local.doClick(0);
            panel.display(new Sighting[]{row}, now - 91000);
            assertTrue(hasLabel(panel, "0 here  ·  0 on other worlds"));
        });
    }

    private boolean hasLabel(Container root, String text)
    {
        for (Component child : root.getComponents())
        {
            if (child instanceof JLabel && text.equals(((JLabel) child).getText())) return true;
            if (child instanceof Container && hasLabel((Container) child, text)) return true;
        }
        return false;
    }

    @Test
    public void panelReservesOneRowPerReportAndFiltersLocally() throws Exception
    {
        SwingUtilities.invokeAndWait(() -> {
            SitedPanel panel = Preview.panel();
            int all = panel.getPreferredSize().height;
            button(panel, "My world").doClick(0);
            assertEquals(3 * 71, all - panel.getPreferredSize().height);
            button(panel, "All worlds").doClick(0);
            assertEquals(all, panel.getPreferredSize().height);
            Sighting row = Sighting.locate(true, DRAGON, 420, BANK);
            row.ageMs = 0L;
            panel.display(new Sighting[]{row, row}, TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) - 91000);
            assertTrue(panel.getPreferredSize().height < all - 3 * 71);
        });
    }
}
