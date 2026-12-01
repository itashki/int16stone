import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Draws the big wire stand and reel textures. Run from the repo root: java art/ReelTextures.java
 * Writes PNGs to src/main/resources/assets/int16stone/textures/block/.
 */
public class ReelTextures {
    static final String OUT = "src/main/resources/assets/int16stone/textures/block/";

    static int shade(int rgb, int d) {
        int r = Math.max(0, Math.min(255, (rgb >> 16 & 255) + d));
        int g = Math.max(0, Math.min(255, (rgb >> 8 & 255) + d));
        int b = Math.max(0, Math.min(255, (rgb & 255) + d));
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    public static void main(String[] args) throws Exception {
        Random rnd = new Random(7);
        BufferedImage stand = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            boolean edge = x == 0 || y == 0 || x == 15 || y == 15;
            stand.setRGB(x, y, shade(edge ? 0x4a4a52 : 0x6a6a74, rnd.nextInt(9) - 4));
        }
        BufferedImage reel = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c;
            if (x < 8) c = shade(y < 8 && (x == 0 || y == 0 || x == 7 || y == 7) ? 0x6b4a2a : 0x8a6238, rnd.nextInt(9) - 4);
            else c = shade(x % 2 == 0 ? 0xc8c8d0 : 0x8e8e98, rnd.nextInt(7) - 3); // wound wire, in stripes
            reel.setRGB(x, y, c);
        }
        ImageIO.write(stand, "png", new File(OUT + "big_wire_connector.png"));
        ImageIO.write(reel, "png", new File(OUT + "big_wire_reel.png"));
    }
}
