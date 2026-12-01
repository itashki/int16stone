import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Draws the encoder textures. Run from the repo root: java art/EncoderTextures.java
 * Writes 16x16 PNGs to src/main/resources/assets/int16stone/textures/block/.
 */
public class EncoderTextures {
    static final String OUT = "src/main/resources/assets/int16stone/textures/block/";
    static final int PANEL = 0x3a3a42, PANEL_DARK = 0x2a2a30, PANEL_LIGHT = 0x4a4a54, EDGE = 0x202026;
    static final int RED = 0xd42a22, RED_DARK = 0x8a1714, RED_LIGHT = 0xff5a4a, RED_HOT = 0xffb0a0;
    static final int CYAN = 0x3cc8e0, CYAN_DARK = 0x1f6f88, CYAN_LIGHT = 0x9af0ff;

    public static void main(String[] args) throws Exception {
        write("redstone_encoder_side", redstoneSide());
        write("redstone_encoder_top", redstoneTop());
        write("block_encoder_top", blockTop());
        write("block_encoder_side", blockSide());
        write("block_encoder_front", blockFront());
    }

    static BufferedImage canvas(int base) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = base;
            if (x == 0 || y == 0 || x == 15 || y == 15) c = EDGE;
            else if ((x + y) % 7 == 0) c = PANEL_DARK;   // faint rivets/noise, keeps the panel from looking flat
            img.setRGB(x, y, 0xff000000 | c);
        }
        return img;
    }

    static void fill(BufferedImage img, int x0, int y0, int x1, int y1, int c) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) img.setRGB(x, y, 0xff000000 | c);
    }

    static void dot(BufferedImage img, int x, int y, int c) {
        img.setRGB(x, y, 0xff000000 | c);
    }

    /** Redstone encoder side: a dark panel with red traces that lead into a central port. */
    static BufferedImage redstoneSide() {
        BufferedImage img = canvas(PANEL);
        fill(img, 2, 7, 13, 8, RED_DARK);      // trace
        fill(img, 7, 2, 8, 13, RED_DARK);      // trace
        fill(img, 5, 5, 10, 10, PANEL_LIGHT);  // port
        fill(img, 6, 6, 9, 9, RED);            // lit core
        dot(img, 7, 7, RED_HOT);
        dot(img, 2, 7, RED); dot(img, 13, 8, RED); dot(img, 8, 2, RED); dot(img, 7, 13, RED);
        return img;
    }

    /** Redstone encoder top: red dust grid, brighter where the signal leaves. */
    static BufferedImage redstoneTop() {
        BufferedImage img = canvas(RED);
        for (int y = 2; y < 14; y += 3) for (int x = 2; x < 14; x += 3) fill(img, x, y, x + 1, y + 1, RED_LIGHT);
        fill(img, 7, 7, 8, 8, RED_HOT);
        return img;
    }

    /** Block encoder top: panel with a cyan grid of read points. */
    static BufferedImage blockTop() {
        BufferedImage img = canvas(PANEL);
        for (int y = 3; y <= 12; y += 4) for (int x = 3; x <= 12; x += 4) fill(img, x, y, x + 1, y + 1, CYAN_DARK);
        dot(img, 4, 4, CYAN); dot(img, 8, 8, CYAN_LIGHT);
        return img;
    }

    /** Block encoder side: panel with a vertical cyan channel. */
    static BufferedImage blockSide() {
        BufferedImage img = canvas(PANEL);
        fill(img, 7, 2, 8, 13, CYAN_DARK);
        fill(img, 3, 7, 12, 8, PANEL_LIGHT);
        dot(img, 7, 7, CYAN); dot(img, 8, 8, CYAN);
        return img;
    }

    /** Block encoder front (the read side): a dark face with a cyan lens. */
    static BufferedImage blockFront() {
        BufferedImage img = canvas(0x1c1c22);
        for (int y = 3; y <= 12; y++) for (int x = 3; x <= 12; x++) {
            double d = Math.hypot(x - 7.5, y - 7.5);
            if (d >= 4.0 && d <= 5.0) dot(img, x, y, CYAN);
        }
        fill(img, 6, 6, 9, 9, CYAN_DARK);
        fill(img, 7, 7, 8, 8, CYAN_LIGHT);
        return img;
    }

    static void write(String name, BufferedImage img) throws Exception {
        ImageIO.write(img, "png", new File(OUT + name + ".png"));
        System.out.println("wrote " + OUT + name + ".png");
    }
}
