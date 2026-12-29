package dev.sited;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

// Original two-pixel tiles. Frames are built once, outside the overlay render loop.
final class SightingArt
{
    private static final String[] MESSENGER = {
        "  #        #",
        "  #g#    #g#",
        "  #yg####gy#",
        "  #sbbbbbbs#",
        " ##bhhhbbbb##",
        "#b#b#bb#bbs#b#",
        " #sbwbbwbbss#",
        "  #sbbbbbss#",
        "   ##sssss##",
        "   #bgwwwgb#",
        "  #bs#gyg#sb#",
        "   #gww#wwg#",
        "   #yyyyyyy#",
        "    #s###s#",
        "    ##  ##"
    };
    private static final String[] WING = {
        "     ##",
        "   ##w#",
        "  #waa#",
        " #waa#",
        "#wad##",
        "#aadw#",
        "#add#",
        "####"
    };
    private static final String[] STAR = {
        "       #",
        "      #w#",
        "      #wa#",
        "     #wwa#",
        "    ##wwaa#",
        " ###wwwwaa####",
        "#wwwwwwwaaaaaa#",
        " #aaaawwwaadd#",
        "  #daawaaadd#",
        "   #daaaadd#",
        "   #aaaaddd#",
        "  #aaaddadd#",
        "  #ad## #add#",
        "  ###    ###"
    };
    private static final String[] LOOT = {
        "   ##  ###",
        "  #yg##gyy#",
        "  #gygygg#",
        "   #yyyy#",
        "   #bbbb##",
        "  #ggyyg#b#",
        " #yggggyg#b#",
        "#yggyygggy##",
        "#yggywgggy#",
        "#ggywwwggg#",
        "#yggywgggy#",
        "#sygyyggyys#",
        " #syyyyyys#",
        "  ########"
    };
    private static final String[] PALETTE = {"#101422", "#ffdf72", "#c88339", "#fff8db",
        "#9de8ff", "#478bbd", "#ff8964", "#ffd4ae", "#a64249"};
    private static final String KEYS = "#gywadbhs";

    private SightingArt() {}

    static BufferedImage[] frames(String kind)
    {
        boolean star = kind.equals("star");
        boolean loot = kind.startsWith("item:");
        Color[] colors = java.util.Arrays.stream(PALETTE).map(Color::decode).toArray(Color[]::new);
        if (kind.equals("lucky") || kind.equals("ninja"))
        {
            boolean mint = kind.equals("lucky");
            colors[6] = new Color(mint ? 0x70e3bd : 0xbfa3ff);
            colors[7] = new Color(mint ? 0xcfffae : 0xf2dcff);
            colors[8] = new Color(mint ? 0x29856d : 0x695497);
        }
        BufferedImage[] frames = new BufferedImage[star || loot ? 1 : 3];
        for (int i = 0; i < frames.length; i++)
        {
            BufferedImage image = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            if (star || loot) stamp(g, star ? STAR : LOOT, colors, loot ? 12 : 9, 10);
            else
            {
                for (int side : new int[]{-1, 1})
                {
                    Graphics2D wing = (Graphics2D) g.create();
                    wing.translate(24 + side * 7, 26);
                    wing.scale(side, 1);
                    wing.rotate(i * 0.73 - 0.23);
                    stamp(wing, WING, colors, 0, -14);
                    wing.dispose();
                }
                stamp(g, MESSENGER, colors, 10, 9);
            }
            g.dispose();
            frames[i] = image;
        }
        return frames;
    }

    private static void stamp(Graphics2D g, String[] art, Color[] colors, int x, int y)
    {
        for (int row = 0; row < art.length; row++)
            for (int col = 0; col < art[row].length(); col++)
            {
                int index = KEYS.indexOf(art[row].charAt(col));
                if (index < 0) continue;
                g.setColor(colors[index]);
                g.fillRect(x + 2 * col, y + 2 * row, 2, 2);
            }
    }
}
