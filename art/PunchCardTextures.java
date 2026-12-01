import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Draws the punch card layers. Run from the repo root: java art/PunchCardTextures.java */
public class PunchCardTextures {
    static final String OUT = "src/main/resources/assets/int16stone/textures/item/";
    static final int X0 = 1, Y0 = 4, W = 14, H = 9, EDGE = 0x3a3a42;

    public static void main(String[] a) throws Exception {
        BufferedImage body = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage over = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = Y0; y < Y0 + H; y++) for (int x = X0; x < X0 + W; x++) {
            boolean corner = (x == X0 || x == X0 + W - 1) && (y == Y0 || y == Y0 + H - 1);
            if (corner) continue;
            int g = 0xe6 - ((x + y) % 3) * 6; // light grayscale so the dye tint stays bright
            body.setRGB(x, y, 0xff000000 | g << 16 | g << 8 | g);
            if (x == X0 || x == X0 + W - 1 || y == Y0 || y == Y0 + H - 1) over.setRGB(x, y, 0xff000000 | EDGE);
        }
        String[] holes = {"#.#..#.#.#", ".#.##..#.."};
        for (int r = 0; r < 2; r++) for (int c = 0; c < 10; c++)
            if (holes[r].charAt(c) == '#') over.setRGB(X0 + 2 + c, Y0 + 2 + r * 3, 0xff000000 | EDGE);
        ImageIO.write(body, "png", new File(OUT + "punch_card.png"));
        ImageIO.write(over, "png", new File(OUT + "punch_card_overlay.png"));

        String blocks = OUT.replace("/item/", "/block/");
        BufferedImage side = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage top = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int w = 0xa0 - (y % 4 == 3 ? 0x18 : 0) - ((x * 7 + y * 3) % 5) * 3; // plank rows with grain
            int c = 0xff000000 | w << 16 | (w * 3 / 4) << 8 | (w * 2 / 5);
            side.setRGB(x, y, c);
            top.setRGB(x, y, c);
        }
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            if (x == 0 || x == 15 || y == 0 || y == 15) top.setRGB(x, y, 0xff000000 | 0x5a3c1e);
        for (int y = 4; y < 12; y++) for (int x = 2; x < 14; x++) {
            boolean edge = x == 2 || x == 13 || y == 4 || y == 11;
            top.setRGB(x, y, 0xff000000 | (edge ? EDGE : (y == 6 || y == 9) && x % 2 == 0 && x > 3 && x < 12 ? 0x70707a : 0xe6e6e6));
        }
        ImageIO.write(side, "png", new File(blocks + "punch_card_table_side.png"));
        ImageIO.write(top, "png", new File(blocks + "punch_card_table_top.png"));
    }
}
