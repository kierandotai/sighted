package dev.sited;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.util.LinkBrowser;

final class PetCard extends JPanel
{
    private static final Color GOLD = new Color(0xffca72);
    private static final Color MINT = new Color(0x83dfbf);
    private static final Color MUTED = new Color(0xb8bec4);
    private final JLabel attempts;
    private final JLabel hint;

    PetCard(PetInfo pet, Runnable close)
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
        attempts = line("Unknown", Color.WHITE, 13, true);
        if (pet.owner != null)
        {
            line("Following " + pet.owner, MUTED, 12, false);
            hint = line(pet.own
                ? "Know your count at the drop? Say pet followed by that number in public chat."
                : "Only the owner can share their count at the drop.", MUTED, 12, false);
            if (pet.attempts > 0) showReport(pet.attempts);
        }
        else hint = line("Owner unavailable", MUTED, 12, false);
        button("Open OSRS Wiki", () -> LinkBrowser.browse(
            "https://oldschool.runescape.wiki/w/Special:Lookup?type=npc&id=" + pet.id));
    }

    void showReport(int count)
    {
        hint.setVisible(false);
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
        button.addActionListener(e -> action.run());
        add(javax.swing.Box.createVerticalStrut(7));
        add(button);
        return button;
    }
}
