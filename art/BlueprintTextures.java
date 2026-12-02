import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Draws the Circuit Blueprint item's layers (the Drafting Table is in art/drafting_table.bbmodel). Run from the repo root:
 * java art/BlueprintTextures.java. Layer 0 is the sheet: grayscale for the dyed blueprints (tinted in Int16stoneClient),
 * blueprint blue for the undyed one. Layer 1, never tinted, is the edge and a circuit drawn in pale lines.
 */
public class BlueprintTextures {
    static final String OUT = "src/main/resources/assets/int16stone/textures/item/";
    static final int X0 = 1, Y0 = 3, W = 14, H = 11, EDGE = 0x2a3442, LINE = 0xe8f0ff, PAD = 0xffffff;

    public static void main(String[] a) throws Exception {
        BufferedImage gray = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage blue = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        BufferedImage over = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = Y0; y < Y0 + H; y++) for (int x = X0; x < X0 + W; x++) {
            boolean edge = x == X0 || x == X0 + W - 1 || y == Y0 || y == Y0 + H - 1;
            boolean grid = (x - X0) % 4 == 0 || (y - Y0) % 4 == 0; // faint drafting grid
            int g = 0xd8 - (grid ? 14 : 0) - ((x + y) % 2) * 4; // light so the dye tint stays bright
            gray.setRGB(x, y, 0xff000000 | g << 16 | g << 8 | g);
            int b = 0xff000000 | (0x2a - (grid ? 6 : 0)) << 16 | (0x5c - (grid ? 10 : 0)) << 8 | (0xb4 - (grid ? 14 : 0));
            blue.setRGB(x, y, b);
            if (edge) over.setRGB(x, y, 0xff000000 | EDGE);
        }
        // the circuit: two inputs into a gate box, one output
        String[] art = {
                "............",
                "o--+........",
                "...|.###....",
                "...+-#.#--o.",
                "...+-#.#....",
                "...|.###....",
                "o--+........",
                "...........",
        };
        for (int r = 0; r < art.length; r++) for (int c = 0; c < art[r].length(); c++) {
            char ch = art[r].charAt(c);
            int x = X0 + 1 + c, y = Y0 + 1 + r;
            if (ch == 'o') over.setRGB(x, y, 0xff000000 | PAD);
            else if (ch != '.') over.setRGB(x, y, 0xff000000 | LINE);
        }
        ImageIO.write(gray, "png", new File(OUT + "circuit_blueprint.png"));
        ImageIO.write(blue, "png", new File(OUT + "circuit_blueprint_plain.png"));
        ImageIO.write(over, "png", new File(OUT + "circuit_blueprint_overlay.png"));
    }
}
