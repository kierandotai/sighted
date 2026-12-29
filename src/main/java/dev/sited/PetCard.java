package dev.sited;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.util.LinkBrowser;

final class PetCard extends JPanel
{
    private static final Color GOLD = new Color(0xffca72);
    private static final Color MINT = new Color(0x83dfbf);
    private static final Color MUTED = new Color(0xb8bec4);
    private final JLabel attempts;

    PetCard(PetInfo pet, HiscoreClient hiscores, Runnable close)
    {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(new Color(0x303338));
        setBorder(BorderFactory.createEmptyBorder(9, 10, 12, 10));
        button("Back to sightings", close);
        line(pet.name, GOLD, 16, true);
        line("How to get it", MINT, 12, true);
        line(pet.guide.method, Color.WHITE, 12, false);
        line("Drop odds", MINT, 12, true);
        line(pet.guide.odds, Color.WHITE, 12, false);
        line("Attempts when earned", MINT, 12, true);
        attempts = line(pet.owner == null ? "Owner unavailable" : "Unknown", Color.WHITE, 12, true);
        if (pet.owner != null)
        {
            line("Following " + pet.owner, MUTED, 12, false);
            if (pet.attempts > 0) showReport(pet.attempts);
            line("Owners can share their count in public chat with the pet out. For example", MUTED, 12, false);
            line("pet 123", GOLD, 14, true);
            if (pet.guide.scores.length > 0)
            {
                line("Current HiScores", MINT, 12, true);
                JLabel totals = line("Today's total can include later attempts.", MUTED, 12, false);
                JButton lookup = button("Look up current totals", null);
                lookup.setToolTipText("Look up this player through RuneLite HiScores");
                lookup.addActionListener(e -> {
                    lookup.setEnabled(false);
                    totals.setText(wrap("Looking up…"));
                    hiscores.lookupAsync(pet.owner, pet.endpoint).orTimeout(10, TimeUnit.SECONDS)
                        .whenComplete((result, error) -> SwingUtilities.invokeLater(() -> {
                            totals.setText(wrap(error == null ? pet.currentScores(result) : "Lookup unavailable."));
                            lookup.setEnabled(true);
                        }));
                });
            }
        }
        button("Open OSRS Wiki", () -> LinkBrowser.browse(
            "https://oldschool.runescape.wiki/w/Special:Lookup?type=npc&id=" + pet.id));
    }

    void showReport(int count)
    {
        attempts.setText(wrap(String.format(Locale.US, "%,d · Owner reported", count)));
    }

    private static String wrap(String text)
    {
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
        return "<html><div style='width:134px'>" + safe + "</div></html>";
    }

    private JLabel line(String text, Color color, int size, boolean bold)
    {
        JLabel label = new JLabel(wrap(text));
        label.setFont(new Font("Dialog", bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setBorder(BorderFactory.createEmptyBorder(bold ? 10 : 4, 0, 1, 0));
        add(label);
        return label;
    }

    private JButton button(String text, Runnable action)
    {
        JButton button = new JButton(text);
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setFont(new Font("Dialog", Font.BOLD, 12));
        if (action != null) button.addActionListener(e -> action.run());
        add(javax.swing.Box.createVerticalStrut(7));
        add(button);
        return button;
    }
}
