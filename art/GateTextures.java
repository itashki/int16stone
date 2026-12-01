import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Draws every signal gate texture. Run from the repo root: java art/GateTextures.java
 * Writes PNGs to src/main/resources/assets/int16stone/textures/block/ and an 8x preview sheet to build/gate-textures-preview.png.
 */
public class GateTextures {
    static final String OUT = "src/main/resources/assets/int16stone/textures/block/";
    static final int EDGE = 0x24242a, RIM = 0x6e6e78, PANEL = 0x18181c, BLUE = 0x285abe, LETTER = 0x9ac0ff;
    static final int[] CASING = {0x34343a, 0x35353b, 0x38383e, 0x32323a, 0x3a3a40, 0x37373d, 0x3b3b41};
    static final int ARITH = 0xe8962a, LOGIC = 0x3cc8e0, BITWISE = 0x58d058, MEMORY = 0xb070e8, TIMER = 0xf0e040, RANDOM = 0xe85a9a;

    static final Map<String, String[]> G = new HashMap<>();
    static {
        G.put("A", new String[]{".#.", "#.#", "###", "#.#", "#.#"});
        G.put("B", new String[]{"##.", "#.#", "##.", "#.#", "##."});
        G.put("D", new String[]{"##.", "#.#", "#.#", "#.#", "##."});
        G.put("L", new String[]{"#..", "#..", "#..", "#..", "###"});
        G.put("N", new String[]{"#.#", "###", "###", "#.#", "#.#"});
        G.put("O", new String[]{"###", "#.#", "#.#", "#.#", "###"});
        G.put("P", new String[]{"##.", "#.#", "##.", "#..", "#.."});
        G.put("R", new String[]{"##.", "#.#", "##.", "#.#", "#.#"});
        G.put("S", new String[]{".##", "#..", ".#.", "..#", "##."});
        G.put("T", new String[]{"###", ".#.", ".#.", ".#.", ".#."});
        G.put("?", new String[]{"###", "..#", ".##", "...", ".#."});
        G.put("+", new String[]{"..#..", "..#..", "#####", "..#..", "..#.."});
        G.put("-", new String[]{"#####"});
        G.put("x", new String[]{"#...#", ".#.#.", "..#..", ".#.#.", "#...#"});
        G.put("/", new String[]{"..#..", ".....", "#####", ".....", "..#.."});
        G.put("%", new String[]{"##..#", "##.#.", "..#..", ".#.##", "#..##"});
        G.put("&", new String[]{".##..", "#..#.", "#..#.", ".##..", "#.#.#", "#..#.", ".##.#"});
        
        G.put("|", new String[]{"#", "#", "#", "#", "#", "#", "#"});
        G.put("^", new String[]{"..#..", ".#.#.", "#...#"});
        G.put("!", new String[]{"#", "#", "#", ".", "#"});
        G.put("=", new String[]{"#####", ".....", "#####"});
        G.put("!=", new String[]{"...#.", "#####", "..#..", "#####", ".#..."});
        G.put("<", new String[]{"...#", "..#.", ".#..", "#...", ".#..", "..#.", "...#"});
        G.put(">", new String[]{"#...", ".#..", "..#.", "...#", "..#.", ".#..", "#..."});
        G.put("->", new String[]{"..#..", "...#.", "#####", "...#.", "..#.."});
        G.put("~", new String[]{".#...", "#.#.#", "...#."});
        G.put("clock", new String[]{"..###..", ".#...#.", "#..#..#", "#..##.#", "#.....#", ".#...#.", "..###.."});
        G.put("tri", new String[]{"#...", "##..", "###.", "##..", "#..."});
        G.put("<=", new String[]{"...#", "..#.", ".#..", "#...", ".#..", "..#.", "...#", "####"});
        G.put(">=", new String[]{"#...", ".#..", "..#.", "...#", "..#.", ".#..", "#...", "####"});
        G.put("<3", new String[]{"..#", ".#.", "#..", ".#.", "..#"});
        G.put(">3", new String[]{"#..", ".#.", "..#", ".#.", "#.."});
        G.put("spiral", new String[]{"#######", "......#", "#####.#", "#...#.#", "#.###.#", "#.....#", "#######"});
        G.put("eye", new String[]{"..###..", ".#...#.", "#..#..#", ".#...#.", "..###.."});
        G.put("crown", new String[]{"#..#..#", "##.#.##", "#######", "#.....#", "#######"});
        G.put("key", new String[]{".##.....", "#..#####", "#..#.#.#", ".##....."});
        G.put("flame", new String[]{"..#..", ".##..", ".###.", "#####", "#####", "#####", ".###."});
        G.put("wave", new String[]{".#.....#.", "#.#...#.#", "...#.#...", "....#...."});
    }

    // sign name -> glyph colour, in CircuitSign order
    static final Object[][] SIGNS = {
        {"spiral", 0x3cc8e0}, {"eye", 0xf0e040}, {"crown", 0xe8962a}, {"key", 0x58d058}, {"flame", 0xe84a3a}, {"wave", 0xb070e8},
    };

    // name -> {family colour, glyph keys}
    static final Object[][] TOPS = {
        {"signal_add", ARITH, "+"}, {"signal_subtract", ARITH, "-"}, {"signal_multiply", ARITH, "x"},
        {"signal_divide", ARITH, "/"}, {"signal_modulo", ARITH, "%"},
        {"signal_and", LOGIC, "&", "&"}, {"signal_or", LOGIC, "|", "|"}, {"signal_xor", LOGIC, "^", "^"},
        {"signal_not", LOGIC, "!"}, {"signal_nor", LOGIC, "N", "O", "R"}, {"signal_nand", LOGIC, "!", "&"},
        {"signal_equal", LOGIC, "="}, {"signal_implies", LOGIC, "->"},
        {"signal_greater", LOGIC, ">"}, {"signal_greater_equal", LOGIC, ">="}, {"signal_less", LOGIC, "<"},
        {"signal_less_equal", LOGIC, "<="}, {"signal_not_equal", LOGIC, "!="},
        {"signal_bit_and", BITWISE, "&"}, {"signal_bit_or", BITWISE, "|"}, {"signal_bit_xor", BITWISE, "^"},
        {"signal_bit_not", BITWISE, "~"}, {"signal_shift_left", BITWISE, "<3", "<3"}, {"signal_shift_right", BITWISE, ">3", ">3"},
        {"signal_sr_latch", MEMORY, "S", "R"}, {"signal_d_flip_flop", MEMORY, "D"}, {"signal_t_flip_flop", MEMORY, "T"},
        {"signal_timer", TIMER, "clock"}, {"signal_random", RANDOM, "?"},
    };
    static final Object[][] INPUTS = {
        {"a", "A"}, {"b", "B"}, {"s", "S"}, {"r", "R"}, {"d", "D"}, {"clock", "tri"}, {"t", "T"}, {"length", "L"}, {"period", "P"},
    };

    static BufferedImage casing(boolean frame) {
        BufferedImage im = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int m = Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y));
                int c = m == 0 ? EDGE : m == 1 ? RIM : CASING[(x * 3 + y * 5 + x * y) % CASING.length];
                im.setRGB(x, y, 0xff000000 | c);
            }
        return im;
    }

    static void fill(BufferedImage im, int x0, int y0, int w, int h, int c) {
        for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) im.setRGB(x, y, 0xff000000 | c);
    }

    /** Draws glyphs side by side with a 1px gap, centred in the box. */
    static void glyphs(BufferedImage im, int bx, int by, int bw, int bh, int color, String... keys) {
        int w = keys.length - 1, h = 0;
        for (String k : keys) { String[] g = G.get(k); w += g[0].length(); h = Math.max(h, g.length); }
        int x = bx + (bw - w) / 2, y0 = by + (bh - h) / 2;
        for (String k : keys) {
            String[] g = G.get(k);
            int y = y0 + (h - g.length) / 2;
            for (int r = 0; r < g.length; r++)
                for (int c = 0; c < g[r].length(); c++) if (g[r].charAt(c) == '#') im.setRGB(x + c, y + r, 0xff000000 | color);
            x += g[0].length() + 1;
        }
    }

    static BufferedImage top(int family, String... keys) {
        BufferedImage im = casing(true);
        fill(im, 2, 2, 12, 12, PANEL);
        fill(im, 7, 2, 2, 1, family);   // arrow toward the front (north edge)
        fill(im, 6, 3, 4, 1, family);
        glyphs(im, 2, 5, 12, 8, family, keys);
        return im;
    }

    static BufferedImage input(String key) {
        BufferedImage im = casing(true);
        fill(im, 3, 3, 10, 10, BLUE);
        fill(im, 4, 4, 8, 8, PANEL);
        glyphs(im, 4, 4, 8, 8, LETTER, key);
        return im;
    }

    static BufferedImage output() {
        BufferedImage im = casing(true);
        fill(im, 4, 4, 8, 8, PANEL);
        fill(im, 5, 5, 6, 6, 0xc01810);
        fill(im, 6, 6, 4, 4, 0xff3a2a);
        return im;
    }

    public static void main(String[] a) throws Exception {
        new File(OUT).mkdirs();
        new File("build").mkdirs();
        LinkedHashMap<String, BufferedImage> all = new LinkedHashMap<>();
        for (Object[] t : TOPS) {
            String[] keys = Arrays.stream(t, 2, t.length).map(Object::toString).toArray(String[]::new);
            all.put((String) t[0], top((Integer) t[1], keys));
        }
        for (Object[] g : SIGNS) {
            BufferedImage im = casing(true);
            fill(im, 2, 2, 12, 12, PANEL);
            glyphs(im, 2, 2, 12, 12, (Integer) g[1], (String) g[0]);
            all.put("circuit_sign_" + g[0], im);
        }
        all.put("signal_gate_top", casing(false));
        all.put("signal_gate_side", casing(false));
        all.put("signal_gate_bottom", casing(false));
        all.put("signal_gate_output", output());
        for (Object[] i : INPUTS) all.put("signal_gate_in_" + i[0], input((String) i[1]));
        for (var e : all.entrySet()) ImageIO.write(e.getValue(), "png", new File(OUT + e.getKey() + ".png"));

        int cols = 8, cell = 16 * 8 + 8, rows = (all.size() + cols - 1) / cols;
        BufferedImage sheet = new BufferedImage(cols * cell, rows * cell, BufferedImage.TYPE_INT_ARGB);
        fill(sheet, 0, 0, sheet.getWidth(), sheet.getHeight(), 0x606068);
        int n = 0;
        for (BufferedImage im : all.values()) {
            int ox = n % cols * cell + 4, oy = n / cols * cell + 4;
            for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) sheet.setRGB(ox + x, oy + y, im.getRGB(x / 8, y / 8));
            n++;
        }
        ImageIO.write(sheet, "png", new File("build/gate-textures-preview.png"));
        System.out.println(all.size() + " textures");
    }
}
