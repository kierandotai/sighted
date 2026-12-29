package dev.sited;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JPopupMenu;
import java.awt.image.BufferedImage;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicToggleButtonUI;
import net.runelite.client.ui.PluginPanel;

final class SitedPanel extends PluginPanel
{
    private static final Color INK = new Color(0x202225);
    private static final Color CARD = new Color(0x303338);
    private static final Color GOLD = new Color(0xffca72);
    private static final Color TEXT = new Color(0xf3efe6);
    private static final Color MUTED = new Color(0xb8bec4);
    private static final Color MINT = new Color(0x83dfbf);
    private static final Font SMALL = new Font("Dialog", Font.PLAIN, 12);
    private static final Font BOLD = SMALL.deriveFont(Font.BOLD);
    private static final int ROW_HEIGHT = 71;

    private final IntSupplier world;
    private final Consumer<String> chat;
    private final ChatAlerts alerts;
    private ChatAlerts.Mode mode = ChatAlerts.Mode.OFF;
    private final BiConsumer<Sighting[], Consumer<Sighting[]>> resolve;
    private final JToggleButton local = new JToggleButton("My world");
    private final JLabel status = new JLabel();
    private final JLabel sourceLabel = new JLabel();
    private final JLabel flagHint = new JLabel("Unverified · Right-click to flag");
    private final Board board = new Board();
    private final JPanel top = new JPanel(new BorderLayout(0, 10));
    private PetCard card;
    private final Timer clock = new Timer(1000, e -> tick());
    private Feed feed;
    private Delivery delivery;
    private long sequence;
    private long lastManual;
    private long nextShare;
    private long nextFlag;
    private boolean requested;
    private boolean offline;
    private long sampled;
    private long messageUntil;
    private String message;
    private Sighting[] rows;
    private int hidden;

    SitedPanel(IntSupplier world)
    {
        this(world, (rows, done) -> done.accept(rows), ignored -> {}, (row, extra) -> {});
    }

    SitedPanel(IntSupplier world, BiConsumer<Sighting[], Consumer<Sighting[]>> resolve,
        Consumer<String> chat, BiConsumer<Sighting, Integer> incoming)
    {
        this.chat = chat;
        this.alerts = new ChatAlerts(chat, incoming);
        this.resolve = resolve;
        this.world = world;
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 8, 8, 8));
        setBackground(INK);
        getParent().setBackground(INK);
        top.setOpaque(false);
        JLabel name = new JLabel(" Sighted", new ImageIcon(icon()), JLabel.LEFT);
        name.setFont(BOLD.deriveFont(19f));
        name.setForeground(GOLD);
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        sourceLabel.setFont(BOLD);
        header.add(name, BorderLayout.WEST);
        header.add(sourceLabel, BorderLayout.EAST);
        top.add(header, BorderLayout.NORTH);
        JPanel filter = new JPanel(new GridLayout(1, 2, 3, 0));
        filter.setOpaque(false);
        ButtonGroup group = new ButtonGroup();
        JToggleButton all = new JToggleButton("All worlds", true);
        for (JToggleButton button : new JToggleButton[]{all, local})
        {
            group.add(button);
            // RuneLite's theme otherwise paints both filter states almost identically.
            button.setUI(new BasicToggleButtonUI());
            button.setFont(BOLD);
            button.setFocusPainted(false);
            button.setBorder(BorderFactory.createEmptyBorder(6, 0, 6, 0));
            button.setOpaque(true);
            button.setToolTipText("Filters this panel only. Chat alerts have separate settings.");
            button.addItemListener(e -> style(button));
            style(button);
            button.addActionListener(e -> update());
            filter.add(button);
        }
        top.add(filter, BorderLayout.CENTER);
        status.setFont(SMALL);
        status.setForeground(MUTED);
        top.add(status, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        board.setOpaque(false);
        board.setToolTipText("Right-click a report to flag it as misleading.");
        board.addMouseListener(new MouseAdapter()
        {
            @Override public void mousePressed(MouseEvent event) { flagMenu(event); }
            @Override public void mouseReleased(MouseEvent event) { flagMenu(event); }
        });
        add(board, BorderLayout.CENTER);
        flagHint.setFont(SMALL.deriveFont(11f));
        flagHint.setForeground(MUTED);
        flagHint.setVisible(false);
        add(flagHint, BorderLayout.SOUTH);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) visibility();
        });
    }


    private static void style(JToggleButton button)
    {
        button.setForeground(button.isSelected() ? INK : TEXT);
        button.setBackground(button.isSelected() ? GOLD : CARD);
    }

    void reset(Feed next, String disabled, ChatAlerts.Mode mode)
    {
        this.mode = mode;
        alerts.reset();
        feed = next;
        if (delivery != null) delivery.stop();
        delivery = next == null ? null : new Delivery(next, this::receive, this::unchanged);
        sequence++;
        offline = requested = false;
        rows = null;
        message = null;
        status.setText(disabled);
        status.setForeground(MUTED);
        if (card != null) hidePet();
        visibility();
        update();
    }

    private void visibility()
    {
        if ((isShowing() && card == null && (feed != null || rows != null)) ||
            (feed != null && mode != ChatAlerts.Mode.OFF))
        {
            clock.start();
            tick();
        }
        else
        {
            clock.stop();
            if (delivery != null)
            {
                if (requested) delivery.tick(now(), false, true);
                else delivery.stop();
            }
        }
    }

    void share(Sighting report)
    {
        hidePet();
        if (report == null)
        {
            notice("Target changed. Nothing sent.");
            return;
        }
        if (now() < nextShare)
        {
            notice("Wait a few seconds before sharing again.");
            return;
        }
        nextShare = now() + 4000;
        alerts.posted(report);
        message = "Sharing " + report.title() + "…";
        messageUntil = now() + 6000;
        update();
        feed.share(report, code -> {
            if (code == null) notice("Couldn’t confirm the share.");
            else if (code == 201)
            {
                chat.accept("Shared · " + ChatAlerts.describe(report));
                message = "Shared " + report.title() + " · W" + report.world;
                messageUntil = now() + 6000;
            }
            else if (code == 200) notice("Already shared · W" + report.world);
            else if (code == 422) notice("World or loot does not qualify.");
            else if (code == 503) notice("Sharing temporarily paused.");
            else if (code == 429) notice("Too many reports. Try later.");
            else notice("Server declined the report.");
            if (code != null && (code == 201 || code == 200) && !delivery.streaming()) delivery.tick(now(), watching(), true);
            tick();
        });
    }

    private void notice(String text)
    {
        chat.accept(text);
        message = text;
        messageUntil = now() + 6000;
        update();
    }

    static long now() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }

    private boolean watching()
    {
        return world.getAsInt() > 0 && (mode != ChatAlerts.Mode.OFF || (card == null && isShowing()));
    }

    private void tick()
    {
        if (mode == ChatAlerts.Mode.OFF || world.getAsInt() <= 0) alerts.reset();
        if (delivery != null) delivery.tick(now(), watching(), requested);
        update();
    }

    private void unchanged()
    {
        // Keep the original sample time so 304 responses cannot extend a sighting.
        offline = false;
        alerts.unchanged(rows, world.getAsInt(), mode);
        if (requested && rows != null) showRecent();
        requested = false;
        update();
    }

    private void receive(Sighting[] result)
    {
        long ticket = ++sequence;
        if (result == null)
        {
            alerts.reset();
            if (requested || (!offline && mode != ChatAlerts.Mode.OFF && world.getAsInt() > 0))
                chat.accept("Feed offline. Check Feed server in Sighted settings.");
            offline = true;
            requested = false;
            update();
            return;
        }
        long start = now();
        resolve.accept(result, named -> {
            if (ticket != sequence) return;
            offline = false;
            long received = now();
            for (Sighting row : named) row.ageMs += received - start;
            alerts.accept(named, world.getAsInt(), mode);
            display(named, received);
            if (requested) showRecent();
            requested = false;
        });
    }

    private void flagMenu(MouseEvent event)
    {
        if (!event.isPopupTrigger() || feed == null || !feed.live() || rows == null) return;
        Feed source = feed;
        long elapsed = now() - sampled;
        int index = event.getY() / ROW_HEIGHT;
        for (Sighting row : rows)
        {
            if (row.ageMs + elapsed >= row.lifetime() || !matchesFilter(row)) continue;
            if (index-- != 0) continue;
            if (row.id == null) return;
            JPopupMenu menu = new JPopupMenu();
            menu.add("Flag misleading report · W" + row.world).addActionListener(click -> {
                if (source != feed) return;
                if (now() < nextFlag) { notice("Wait before flagging again."); return; }
                nextFlag = now() + 4000;
                source.flag(row.id, code -> {
                    if (code == null) notice("Couldn’t confirm the flag.");
                    else if (code == 200 || code == 202) notice("Flag received. Thanks.");
                    else if (code == 403) notice("Cannot flag from the reporting network.");
                    else if (code == 404) notice("Report no longer active.");
                    else notice("Flag unavailable. Try later.");
                });
            });
            menu.show(board, event.getX(), event.getY());
            return;
        }
    }

    void display(Sighting[] data, long start)
    {
        rows = data;
        sampled = start;
        update();
    }

    void recent()
    {
        if (feed == null) { chat.accept("Enable Community feed in Sighted settings."); return; }
        if (rows == null || offline || (!delivery.streaming() && now() - sampled >= 5000))
        {
            if (requested || (lastManual != 0 && now() - lastManual < 5000)) return;
            lastManual = now();
            requested = true;
            tick();
            return;
        }
        showRecent();
    }

    private void showRecent()
    {
        long elapsed = now() - sampled;
        int shown = 0;
        for (Sighting row : rows)
        {
            if (row.ageMs + elapsed >= row.lifetime()) continue;
            chat.accept(ChatAlerts.describe(row) + " · " + (row.ageMs + elapsed) / 1000 + "s ago");
            if (++shown == 3) break;
        }
        if (shown == 0) chat.accept("Nothing recent. Type ::sighted for a private preview.");
    }

    void showPet(PetInfo info)
    {
        if (card != null) remove(card);
        card = new PetCard(info, this::hidePet);
        flagHint.setVisible(false);
        remove(board);
        remove(top);
        add(card, BorderLayout.CENTER);
        visibility();
        refreshLayout();
    }

    void hidePet()
    {
        if (card == null) return;
        remove(card);
        card = null;
        add(top, BorderLayout.NORTH);
        add(board, BorderLayout.CENTER);
        refreshLayout();
        visibility();
    }

    private void refreshLayout()
    {
        revalidate();
        repaint();
        getScrollPane().getVerticalScrollBar().setValue(0);
    }

    private boolean matchesFilter(Sighting row)
    {
        return !local.isSelected() || world.getAsInt() == row.world;
    }

    private void update()
    {
        sourceLabel.setText(feed == null ? "" : world.getAsInt() <= 0 ? "Paused" : offline ? "Offline" : rows == null ? "Connecting" :
            feed.live() ? delivery.streaming() ? "Live" : "Polling" : "Custom");
        sourceLabel.setForeground(offline ? GOLD : rows == null ? MUTED : MINT);
        long elapsed = now() - sampled;
        int count = 0;
        hidden = 0;
        if (rows != null) for (Sighting row : rows)
        {
            if (row.ageMs + elapsed >= row.lifetime()) continue;
            if (matchesFilter(row)) count++;
            else hidden++;
        }
        if (feed != null || rows != null)
        {
            String label = rows == null ? "Checking for sightings…" : count + " recent  ·  All worlds";
            if (rows != null && local.isSelected())
                label = count + " here  ·  " + hidden + (hidden == 1 ? " on another world" : " on other worlds");
            if (offline) label = rows == null ? "Feed offline · Retrying" : "Offline · Updated " + age(elapsed) + " ago";
            if (world.getAsInt() <= 0 && feed != null) label = "Sign in to receive sightings.";
            boolean notice = message != null && now() < messageUntil;
            status.setText(notice ? message : label);
            status.setForeground(notice || offline ? GOLD : MUTED);
        }
        flagHint.setVisible(card == null && count > 0 && feed != null && feed.live());
        int h = Math.max(75, count * ROW_HEIGHT);
        if (board.getPreferredSize().height != h)
        {
            board.setPreferredSize(new Dimension(1, h));
            revalidate();
        }
        board.repaint();
    }

    private static String age(long ms)
    {
        return ms < 60000 ? ms / 1000 + "s" : ms / 60000 + "m";
    }

    private final class Board extends JPanel
    {
        @Override
        protected void paintComponent(Graphics graphics)
        {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            long elapsed = now() - sampled;
            int y = 0;
            int width = getWidth();
            if (rows != null) for (Sighting row : rows)
            {
                long age = row.ageMs + elapsed;
                if (age >= row.lifetime() || !matchesFilter(row)) continue;
                boolean here = row.world == world.getAsInt();
                g.setColor(CARD);
                g.fillRoundRect(0, y, width, ROW_HEIGHT - 6, 9, 9);
                g.setColor(here ? MINT : MUTED);
                g.setFont(BOLD);
                g.drawString("W" + row.world, 9, y + 17);
                if (here) g.drawString("· Here", 49, y + 17);
                String when = age(age) + " ago";
                g.setColor(MUTED);
                g.setFont(SMALL);
                g.drawString(when, width - 9 - g.getFontMetrics().stringWidth(when), y + 17);
                badge(g, row.kind, 9, y + 27);
                g.setColor(TEXT);
                g.setFont(BOLD.deriveFont(13f));
                String title = row.title();
                int end = title.length();
                while (end > 0 && g.getFontMetrics().stringWidth(title) > width - 43)
                    title = row.title().substring(0, --end) + "…";
                g.drawString(title, 37, y + 36);
                g.setColor(MUTED);
                g.setFont(SMALL);
                g.drawString(row.location(), 37, y + 54);
                y += ROW_HEIGHT;
            }
            if (y == 0 && rows != null)
            {
                g.setColor(TEXT);
                g.setFont(BOLD);
                g.drawString(local.isSelected() ? "Nothing recent here." : "Nothing recent yet.", 3, 17);
                g.setFont(SMALL);
                g.setColor(MUTED);
                if (hidden > 0)
                {
                    g.setColor(GOLD);
                    g.drawString("Select All worlds to see", 3, 38);
                    g.drawString("reports from other worlds.", 3, 54);
                }
                else
                {
                    g.drawString("Share rare implings, stars or", 3, 38);
                    g.drawString("public loot worth 10,000+ gp.", 3, 54);
                }
            }
            g.dispose();
        }
    }

    private static void badge(Graphics2D g, String kind, int x, int y)
    {
        if (kind.contains(":"))
        {
            g.setColor(GOLD);
            g.setFont(BOLD);
            g.drawString(kind.startsWith("npc:") ? "N" : kind.startsWith("item:") ? "I" : "O", x + 4, y + 14);
            return;
        }
        Color color = "star".equals(kind) ? new Color(0x89c5ff) : "dragon".equals(kind)
            ? new Color(0xff876e) : "lucky".equals(kind) ? MINT : new Color(0xc9a6ff);
        String[] pixels = "star".equals(kind) ? new String[]{
            "    +    ", "   +#+   ", "   +#+   ", " ++###++ ", "+#######+",
            " ++###++ ", "   +#+   ", "   +#+   ", "    +    "
        } : new String[]{
            "+       +", "++  #  ++", "+#++#++#+", " +#####+ ", "  +###+  ",
            " +++#+++ ", "++ +#+ ++", "   +#+   ", "    +    "
        };
        for (int r = 0; r < pixels.length; r++) for (int c = 0; c < 9; c++)
        {
            char p = pixels[r].charAt(c);
            if (p == ' ') continue;
            g.setColor(p == '#' ? TEXT : color);
            g.fillRect(x + c * 2, y + r * 2, 2, 2);
        }
    }

    static BufferedImage icon()
    {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(GOLD);
        g.fillPolygon(new int[]{0, 5, 8, 11, 16, 11, 8, 5}, new int[]{8, 5, 0, 5, 8, 11, 16, 11}, 8);
        g.setColor(INK);
        g.fillRect(6, 6, 4, 4);
        g.dispose();
        return image;
    }
}
