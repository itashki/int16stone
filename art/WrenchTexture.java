import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Draws the wrench item sprite: open-end wrench, handle lower left, jaw upper right.
 * Run from the repo root: java art/WrenchTexture.java
 */
public class WrenchTexture {
    static final String OUT = "src/main/resources/assets/int16stone/textures/item/wrench.png";
    static final int OUTLINE = 0xff2a2d33, DARK = 0xff6b7079, MID = 0xff9aa0a9, LIGHT = 0xffd4d9e0;

    // jaw head, rows 1..5; the 1 px notch at x=12 opens upward
    static final String[] HEAD = {
        "..........##.##.",
        ".........###.###",
        ".........#######",
        ".........#######",
        "..........#####.",
    };

    static boolean body(int x, int y) {
        if (x >= 1 && x <= 10 && y >= 5 && Math.abs(x + y - 15) <= 1) return true; // handle, 3 diagonals
        return y >= 1 && y <= 5 && x >= 0 && x < 16 && HEAD[y - 1].charAt(x) == '#';
    }

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (!body(x, y)) continue;
            boolean edge = !body(x - 1, y) || !body(x + 1, y) || !body(x, y - 1) || !body(x, y + 1);
            int c;
            if (edge) c = OUTLINE;
            else if (!body(x - 1, y - 1) || !body(x, y - 1) && !body(x - 1, y)) c = LIGHT; // upper-left highlight
            else c = (x + y) % 2 == 0 ? MID : DARK;
            img.setRGB(x, y, c);
        }
        ImageIO.write(img, "png", new File(OUT));
    }
}
