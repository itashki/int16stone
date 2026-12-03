import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Draws every texture of the mod from one palette, so blocks, plates, items and wires share a look.
 * Run from the repo root: java art/Textures.java
 * Writes PNGs under src/main/resources/assets/int16stone/textures/ and 8x preview sheets to build/textures-*.png.
 * This file stands in for the .pxo sources that CLAUDE.md puts in art/.
 */
public class Textures {
    static final String ROOT = "src/main/resources/assets/int16stone/textures/";

    // ---- palette -------------------------------------------------------------------------------------------------
    // smooth stone casing, dark to light
    static final int ST0 = 0x6f7278, ST1 = 0x85888e, ST2 = 0x979a9f, ST3 = 0xa1a4a9, ST4 = 0xabaeb2, ST5 = 0xbbbec1;
    // slate: chips, screens and sockets
    static final int SL0 = 0x17191e, SL1 = 0x1f2228, SL2 = 0x2a2d35, SL3 = 0x3a3e49, SL4 = 0x4d525f;
    static final int CU0 = 0x7d4426, CU1 = 0xa65c33, CU2 = 0xcf7c45, CU3 = 0xe9a36c, CU4 = 0xf7cfa2; // copper
    static final int CE0 = 0x8f8168, CE1 = 0xb9aa8e, CE2 = 0xd9ccb2, CE3 = 0xefe6d2;               // glazed ceramic
    static final int IR0 = 0x2c2e33, IR1 = 0x44474e, IR2 = 0x5f636b, IR3 = 0x80858e;               // dark iron
    static final int WD0 = 0x4f3620, WD1 = 0x6b4a2b, WD2 = 0x8a6238, WD3 = 0xa67c48, WD4 = 0xbf965c; // wood
    static final int IN0 = 0x23408a, IN1 = 0x3563c8, IN2 = 0x5a8cf0, IN3 = 0xa5c4ff;               // input blue
    static final int OUT0 = 0x7c1a12, OUT1 = 0xb92a1c, OUT2 = 0xea4a34, OUT3 = 0xff9a7c;           // output and redstone red
    static final int ARITH = 0xf0a23c, LOGIC = 0x4cc6de, BITWISE = 0x6ad26a, MEMORY = 0xb68af0, TIMER = 0xeede58, RANDOM = 0xee6aa6;
    static final int CYAN0 = 0x1c6478, CYAN1 = 0x2f9db8, CYAN2 = 0x58d0e6, CYAN3 = 0xb4f2fb;

    // ---- colour maths --------------------------------------------------------------------------------------------
    static int ch(int c, int s) { return c >> s & 255; }
    static int rgb(double r, double g, double b) {
        return clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }
    static int clamp(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }
    static int mix(int a, int b, double t) {
        return rgb(ch(a, 16) + (ch(b, 16) - ch(a, 16)) * t, ch(a, 8) + (ch(b, 8) - ch(a, 8)) * t, ch(a, 0) + (ch(b, 0) - ch(a, 0)) * t);
    }
    static int mul(int c, double f) { return rgb(ch(c, 16) * f, ch(c, 8) * f, ch(c, 0) * f); }

    /** A repeatable 0..1 value per pixel and seed. */
    static double hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffff) / 65535.0;
    }

    /** Smooth blotches: {@link #hash} on a grid of {@code cell} pixels, blended between the grid points. */
    static double blotch(int x, int y, int seed, int cell) {
        int gx = Math.floorDiv(x, cell), gy = Math.floorDiv(y, cell);
        double fx = (double) Math.floorMod(x, cell) / cell, fy = (double) Math.floorMod(y, cell) / cell;
        double a = hash(gx, gy, seed), b = hash(gx + 1, gy, seed), c = hash(gx, gy + 1, seed), d = hash(gx + 1, gy + 1, seed);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    // ---- canvas --------------------------------------------------------------------------------------------------
    static final class Tex {
        final int w, h;
        final int[] px; // ARGB; 0 is transparent

        Tex(int w, int h) { this.w = w; this.h = h; px = new int[w * h]; }
        Tex() { this(16, 16); }

        boolean in(int x, int y) { return x >= 0 && y >= 0 && x < w && y < h; }
        void set(int x, int y, int c) { if (in(x, y)) px[y * w + x] = 0xff000000 | c; }
        void clear(int x, int y) { if (in(x, y)) px[y * w + x] = 0; }
        int get(int x, int y) { return in(x, y) ? px[y * w + x] & 0xffffff : 0; }
        boolean has(int x, int y) { return in(x, y) && px[y * w + x] >>> 24 != 0; }
        void rect(int x0, int y0, int w, int h, int c) {
            for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) set(x, y, c);
        }
        void hline(int x0, int x1, int y, int c) { for (int x = x0; x <= x1; x++) set(x, y, c); }
        void vline(int x, int y0, int y1, int c) { for (int y = y0; y <= y1; y++) set(x, y, c); }
        /** Darkens or lightens what is already there. */
        void shade(int x, int y, double f) { if (has(x, y)) set(x, y, mul(get(x, y), f)); }
        void shadeRect(int x0, int y0, int w, int h, double f) {
            for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) shade(x, y, f);
        }
        void blit(Tex o, int dx, int dy) {
            for (int y = 0; y < o.h; y++) for (int x = 0; x < o.w; x++) if (o.has(x, y)) set(dx + x, dy + y, o.get(x, y));
        }
        Tex copy() { Tex t = new Tex(w, h); System.arraycopy(px, 0, t.px, 0, px.length); return t; }
        /** A quarter turn clockwise. */
        Tex turned() {
            Tex t = new Tex(h, w);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) t.px[x * t.w + (h - 1 - y)] = px[y * w + x];
            return t;
        }
        BufferedImage image() {
            BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            im.setRGB(0, 0, w, h, px, 0, w);
            return im;
        }
    }

    static final Map<String, Tex> ALL = new LinkedHashMap<>();
    static void put(String path, Tex t) { ALL.put(path, t); }

    // ---- materials -----------------------------------------------------------------------------------------------
    /** Smooth stone without a frame: soft blotches of three close greys and a few darker specks. */
    static void stone(Tex t, int x0, int y0, int w, int h, int seed) {
        for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) {
            double n = 0.7 * blotch(x, y, seed, 4) + 0.3 * hash(x, y, seed + 1);
            int c = n < 0.36 ? ST2 : n < 0.68 ? ST3 : ST4;
            if (hash(x, y, seed + 2) < 0.02) c = ST1;
            t.set(x, y, c);
        }
    }

    /** A stone slab face: a dark edge all round, lit from the top left. */
    static Tex plate(int seed) {
        Tex t = new Tex();
        stone(t, 0, 0, 16, 16, seed);
        frame(t, 0, 0, 16, 16);
        return t;
    }

    /** The edge of a raised stone surface: dark outline, a light lip on the top and left, a shaded one on the bottom and right. */
    static void frame(Tex t, int x0, int y0, int w, int h) {
        int x1 = x0 + w - 1, y1 = y0 + h - 1;
        for (int x = x0; x <= x1; x++) { t.set(x, y0, ST1); t.set(x, y1, ST0); }
        for (int y = y0; y <= y1; y++) { t.set(x0, y, ST1); t.set(x1, y, ST0); }
        t.set(x0, y0, ST2);
        t.set(x1, y1, mul(ST0, 0.9));
        for (int x = x0 + 1; x < x1; x++) { t.set(x, y0 + 1, ST5); t.shade(x, y1 - 1, 0.9); }
        for (int y = y0 + 1; y < y1; y++) { t.set(x0 + 1, y, ST5); t.shade(x1 - 1, y, 0.9); }
        t.set(x1 - 1, y0 + 1, ST4);
        t.set(x0 + 1, y1 - 1, ST4);
    }

    /** A block face of the casing: a framed stone slab with a rivet in each corner. */
    static Tex casing(int seed) {
        Tex t = plate(seed);
        for (int[] p : new int[][] {{3, 3}, {12, 3}, {3, 12}, {12, 12}}) {
            t.set(p[0], p[1], ST0);
            t.set(p[0] - 1, p[1] - 1, ST5);
        }
        return t;
    }

    /** A slate tile: lit top and left edges, shaded bottom and right ones. */
    static void slate(Tex t, int x0, int y0, int w, int h) {
        t.rect(x0, y0, w, h, SL2);
        t.hline(x0, x0 + w - 1, y0, SL3);
        t.vline(x0, y0, y0 + h - 1, SL3);
        t.hline(x0, x0 + w - 1, y0 + h - 1, SL1);
        t.vline(x0 + w - 1, y0, y0 + h - 1, SL1);
        t.set(x0, y0, SL4);
        t.set(x0 + w - 1, y0, SL2);
        t.set(x0, y0 + h - 1, SL2);
        t.set(x0 + w - 1, y0 + h - 1, SL0);
    }

    /** The shadow a raised part throws on what lies under and right of it. */
    static void shadow(Tex t, int x0, int y0, int w, int h) {
        for (int x = x0 + 1; x <= x0 + w; x++) t.shade(x, y0 + h, 0.8);
        for (int y = y0 + 1; y < y0 + h; y++) t.shade(x0 + w, y, 0.8);
    }

    // ---- glyphs --------------------------------------------------------------------------------------------------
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
        G.put("?", new String[]{"##.", "..#", ".#.", "...", ".#."});
        G.put("+", new String[]{"..#..", "..#..", "#####", "..#..", "..#.."});
        G.put("-", new String[]{"#####"});
        G.put("x", new String[]{"#...#", ".#.#.", "..#..", ".#.#.", "#...#"});
        G.put("/", new String[]{"..#..", ".....", "#####", ".....", "..#.."});
        G.put("%", new String[]{"##..#", "##.#.", "..#..", ".#.##", "#..##"});
        G.put("&", new String[]{".##..", "#..#.", ".##..", "#.#.#", "#..#.", ".##.#"});
        G.put("|", new String[]{"#", "#", "#", "#", "#", "#"});
        G.put("^", new String[]{"..#..", ".#.#.", "#...#"});
        G.put("!", new String[]{"#", "#", "#", ".", "#"});
        G.put("=", new String[]{"#####", ".....", "#####"});
        G.put("!=", new String[]{"...#.", "#####", "..#..", "#####", ".#..."});
        G.put("<", new String[]{"...#", "..#.", ".#..", "#...", ".#..", "..#.", "...#"});
        G.put(">", new String[]{"#...", ".#..", "..#.", "...#", "..#.", ".#..", "#..."});
        G.put("->", new String[]{"..#..", "...#.", "#####", "...#.", "..#.."});
        G.put("~", new String[]{".#...", "#.#.#", "...#."});
        G.put("clock", new String[]{".####.", "#..#.#", "#..#.#", "#..###", "#....#", ".####."});
        G.put("hourglass", new String[]{"#####", ".#.#.", "..#..", ".#.#.", "#####"});
        G.put("tri", new String[]{"#..", "##.", "###", "##.", "#.."});
        G.put("rec", new String[]{".###.", "#####", "#####", "#####", ".###."});
        G.put("<=", new String[]{"..#", ".#.", "#..", ".#.", "..#", "###"});
        G.put(">=", new String[]{"#..", ".#.", "..#", ".#.", "#..", "###"});
        G.put("<3", new String[]{"..#", ".#.", "#..", ".#.", "..#"});
        G.put(">3", new String[]{"#..", ".#.", "..#", ".#.", "#.."});
        G.put("spiral", new String[]{"#######", "......#", "#####.#", "#...#.#", "#.###.#", "#.....#", "#######"});
        G.put("eye", new String[]{"..###..", ".#...#.", "#..#..#", ".#...#.", "..###.."});
        G.put("crown", new String[]{"#..#..#", "##.#.##", "#######", "#.....#", "#######"});
        G.put("key", new String[]{".##.....", "#..#####", "#..#.#.#", ".##....."});
        G.put("flame", new String[]{"..#..", ".##..", ".###.", "#####", "#####", "#####", ".###."});
        G.put("split", new String[]{"....###.#", "...#.....", "####.##.#", "...#.....", "....###.#"});
        G.put("merge", new String[]{"#.###....", ".....#...", "#.##.####", ".....#...", "#.###...."});
        G.put("wave", new String[]{".#.....#.", "#.#...#.#", "...#.#...", "....#...."});
    }

    /** Draws glyphs side by side with a 1 px gap, centred in the box; lit at the top, a shade darker at the bottom. */
    static void glyphs(Tex t, int bx, int by, int bw, int bh, int color, String... keys) {
        int w = keys.length - 1, h = 0;
        for (String k : keys) { String[] g = G.get(k); w += g[0].length(); h = Math.max(h, g.length); }
        int x = bx + (bw - w + 1) / 2, y0 = by + (bh - h) / 2;
        for (String k : keys) {
            String[] g = G.get(k);
            int y = y0 + (h - g.length) / 2;
            for (int r = 0; r < g.length; r++) for (int c = 0; c < g[r].length(); c++) {
                if (g[r].charAt(c) != '#') continue;
                double v = h <= 1 ? 0.5 : (double) (y + r - y0) / (h - 1);
                t.set(x + c, y + r, v < 0.34 ? mix(color, 0xffffff, 0.22) : v > 0.67 ? mul(color, 0.86) : color);
            }
            x += g[0].length() + 1;
        }
    }

    // name -> {family colour, glyph keys}
    static final Object[][] GATES = {
        {"add", ARITH, "+"}, {"subtract", ARITH, "-"}, {"multiply", ARITH, "x"}, {"divide", ARITH, "/"}, {"modulo", ARITH, "%"},
        {"and", LOGIC, "&", "&"}, {"or", LOGIC, "|", "|"}, {"xor", LOGIC, "^", "^"}, {"not", LOGIC, "!"},
        {"nor", LOGIC, "!", "|", "|"}, {"nand", LOGIC, "!", "&"}, {"equal", LOGIC, "="}, {"implies", LOGIC, "->"},
        {"greater", LOGIC, ">3"}, {"greater_equal", LOGIC, ">="}, {"less", LOGIC, "<3"}, {"less_equal", LOGIC, "<="},
        {"not_equal", LOGIC, "!="},
        {"bit_and", BITWISE, "&"}, {"bit_or", BITWISE, "|"}, {"bit_xor", BITWISE, "^"}, {"bit_not", BITWISE, "~"},
        {"shift_left", BITWISE, "<3", "<3"}, {"shift_right", BITWISE, ">3", ">3"},
        {"sr_latch", MEMORY, "S", "R"}, {"d_flip_flop", MEMORY, "D"}, {"t_flip_flop", MEMORY, "T"},
        {"timer", TIMER, "clock"}, {"random", RANDOM, "?"}, {"delay", TIMER, "hourglass"},
        {"bit_split", BITWISE, "split"}, {"bit_merge", BITWISE, "merge"},
    };
    // gates whose one input is at the back; the rest take two at the back corners, and the timer a third between them
    static final List<String> ONE_INPUT = List.of("not", "bit_not", "t_flip_flop", "bit_merge"), THREE_INPUTS = List.of("timer");

    // ---- gate plates ---------------------------------------------------------------------------------------------
    // post centres on a plate facing north, as in PostSpot
    static final int[] FRONT = {8, 2}, BACK = {8, 14}, LEFT = {2, 14}, RIGHT = {14, 14}, CENTRE = {8, 8};

    /** Where a post stands: its 2x2 foot, the shadow beside it and a copper lead toward the plate's middle. */
    static void post(Tex t, int[] at, boolean out) {
        int x = at[0] - 1, y = at[1] - 1;
        t.rect(x, y, 2, 2, out ? OUT1 : IN1);
        shadow(t, x, y, 2, 2);
    }

    /** The label tile of a gate: 14x8, raised one pixel by the model. */
    static void chip(Tex t, int color, String... keys) {
        slate(t, 1, 4, 14, 8);
        if (keys.length > 0) glyphs(t, 2, 5, 12, 6, color, keys);
        shadow(t, 1, 4, 14, 8);
    }

    static Tex gate(String name, int color, String... keys) {
        Tex t = plate(name.hashCode());
        chip(t, color, keys);
        // copper leads from the posts to the chip
        t.rect(7, 3, 2, 1, CU2);
        post(t, FRONT, true);
        if (ONE_INPUT.contains(name) || THREE_INPUTS.contains(name)) {
            t.rect(7, 12, 2, 1, CU2);
            post(t, BACK, false);
        }
        if (!ONE_INPUT.contains(name)) {
            t.rect(1, 12, 2, 1, CU2);
            t.rect(13, 12, 2, 1, CU2);
            post(t, LEFT, false);
            post(t, RIGHT, false);
        }
        return t;
    }

    /** The Empty Gate: a plate with an empty socket where a gate's chip goes. */
    static Tex emptyGate() {
        Tex t = plate(7);
        t.rect(1, 4, 14, 8, ST1);
        stone(t, 2, 5, 12, 6, 11);
        t.shadeRect(2, 5, 12, 6, 0.88);
        t.hline(2, 13, 5, mul(ST1, 0.92));
        t.vline(2, 5, 10, mul(ST1, 0.92));
        for (int[] p : new int[][] {{3, 6}, {12, 6}, {3, 9}, {12, 9}}) t.set(p[0], p[1], CU1);
        return t;
    }

    // ---- devices and the parts every plate model shares ----------------------------------------------------------
    /**
     * The atlas of small parts of the plate models: post sides (input at 0,0 and output at 2,0, 2x4 each), the post top (4,0),
     * the chip's lit and shaded edges (rows 6 and 7), the plate's side (rows 8-9) and the block encoder's sensor (rows 10-15).
     */
    static Tex plateParts() {
        Tex t = new Tex();
        int[][] bands = {{IN2, IN0}, {OUT2, OUT0}};
        for (int i = 0; i < 2; i++) {
            int x = i * 2;
            t.set(x, 0, CU4); t.set(x + 1, 0, CU2);
            t.set(x, 1, CU3); t.set(x + 1, 1, CU1);
            t.set(x, 2, CE3); t.set(x + 1, 2, CE1);
            t.set(x, 3, bands[i][0]); t.set(x + 1, 3, bands[i][1]);
        }
        t.set(4, 0, CU4); t.set(5, 0, CU3); t.set(4, 1, CU3); t.set(5, 1, CU1);
        t.hline(0, 15, 6, SL3);
        t.hline(0, 15, 7, SL1);
        stone(t, 0, 8, 16, 2, 21);
        t.hline(0, 15, 8, ST5);
        t.hline(0, 15, 9, ST1);
        t.set(0, 8, ST4); t.set(15, 8, ST3); t.set(0, 9, ST1); t.set(15, 9, ST0);
        // sensor: its top (6x3 at 0,10), its lens face (6x3 at 6,10) and a plain side (3x3 at 12,10)
        t.rect(0, 10, 6, 3, IR1);
        t.hline(0, 5, 10, IR2);
        t.set(0, 10, IR3);
        t.rect(6, 10, 6, 3, IR0);
        t.rect(7, 11, 4, 1, CYAN1);
        t.set(8, 11, CYAN3); t.set(9, 11, CYAN2);
        t.hline(6, 11, 10, IR2);
        t.rect(12, 10, 3, 3, IR1);
        t.hline(12, 14, 10, IR2);
        t.hline(12, 14, 12, IR0);
        return t;
    }

    /**
     * The Signal Gearbox's arrow as seen from above, pointing up (toward the output end). The model builds it from boxes:
     * a head of four rows (4-7) and a shaft (rows 8-11), each box's top taking the pixels under it. Row 15 is the boxes' sides.
     */
    static Tex gearboxArrow() {
        Tex t = new Tex();
        for (int r = 0; r < 4; r++) {
            t.hline(7 - r, 8 + r, 4 + r, OUT1);
            t.set(7 - r, 4 + r, r == 3 ? OUT0 : OUT2);
            t.set(8 + r, 4 + r, r == 3 ? OUT0 : OUT2);
        }
        t.rect(6, 8, 4, 4, OUT1);
        t.hline(6, 9, 11, OUT0);
        t.hline(0, 15, 15, OUT0);
        return t;
    }

    /** A slate tile with its corners cut, for the round pads of the centre-post devices. */
    static void pad(Tex t, int x0, int y0, int w, int h, Tex under) {
        slate(t, x0, y0, w, h);
        for (int[] c : new int[][] {{x0, y0}, {x0 + w - 1, y0}, {x0, y0 + h - 1}, {x0 + w - 1, y0 + h - 1}}) t.set(c[0], c[1], under.get(c[0], c[1]));
        t.set(x0 + 1, y0 + 1, SL4);
        shadow(t, x0, y0, w, h);
    }

    /** Signal Emitter: the post stands in an amber dial. */
    static Tex emitter() {
        Tex t = plate(31);
        Tex under = t.copy();
        pad(t, 3, 3, 10, 10, under);
        // the dial: a ring of amber ticks round the post
        for (int[] p : new int[][] {{7, 5}, {8, 5}, {10, 7}, {10, 8}, {7, 10}, {8, 10}, {5, 7}, {5, 8}}) t.set(p[0], p[1], ARITH);
        for (int[] p : new int[][] {{6, 6}, {9, 6}, {6, 9}, {9, 9}}) t.set(p[0], p[1], mul(ARITH, 0.7));
        post(t, CENTRE, true);
        // leads to the four edges, as it emits on every channel
        for (int i = 0; i < 2; i++) {
            t.set(7 + i, 1, CU2); t.set(7 + i, 2, CU1);
            t.set(7 + i, 13, CU2); t.set(7 + i, 14, CU1);
            t.set(1, 7 + i, CU2); t.set(2, 7 + i, CU1);
            t.set(13, 7 + i, CU2); t.set(14, 7 + i, CU1);
        }
        return t;
    }

    /** Reader: a dark screen for the table the renderer draws, the post on its far edge. */
    static Tex reader() {
        Tex t = plate(41);
        t.rect(1, 1, 14, 14, SL0);
        for (int y = 2; y < 14; y += 2) t.hline(2, 13, y, SL1);
        t.hline(1, 14, 1, IN0);
        t.hline(1, 14, 14, IN0);
        t.vline(1, 1, 14, IN0);
        t.vline(14, 1, 14, IN0);
        for (int[] c : new int[][] {{1, 1}, {14, 1}, {1, 14}, {14, 14}}) t.set(c[0], c[1], SL2);
        post(t, FRONT, false);
        return t;
    }

    /** Signal Decoder: redstone runs from the pad round the post out to all four edges; {@code on} lights it. */
    static Tex decoder(boolean on) {
        Tex t = plate(51);
        Tex under = t.copy();
        int line = on ? OUT2 : OUT0, hot = on ? OUT3 : OUT1;
        for (int i = 0; i < 2; i++) {
            t.vline(7 + i, 1, 14, i == 0 ? hot : line);
            t.hline(1, 14, 7 + i, i == 0 ? hot : line);
        }
        // a wider pad where the power leaves at each edge
        t.rect(6, 1, 4, 1, line); t.rect(6, 14, 4, 1, line); t.rect(1, 6, 1, 4, line); t.rect(14, 6, 1, 4, line);
        pad(t, 4, 4, 8, 8, under);
        t.rect(6, 6, 4, 4, on ? OUT1 : OUT0);
        post(t, CENTRE, false);
        return t;
    }

    /** Redstone Encoder: four red arrows point in from the edges to the pad round the post. */
    static Tex redstoneEncoder() {
        Tex t = plate(61);
        Tex under = t.copy();
        Tex arrow = new Tex(6, 3);
        arrow.hline(0, 5, 0, OUT2);
        arrow.hline(1, 4, 1, OUT1);
        arrow.hline(2, 3, 2, OUT0);
        Tex a = arrow;
        t.blit(a, 5, 1);
        a = a.turned(); t.blit(a, 12, 5);
        a = a.turned(); t.blit(a, 5, 12);
        a = a.turned(); t.blit(a, 1, 5);
        pad(t, 4, 4, 8, 8, under);
        t.rect(6, 6, 4, 4, CU1);
        t.hline(6, 9, 6, CU2);
        post(t, CENTRE, true);
        return t;
    }

    /** Block Encoder: the sensor sits on the front edge, a level gauge on the chip, the post at the back. */
    static Tex blockEncoder() {
        Tex t = plate(71);
        t.rect(5, 0, 6, 3, IR0);
        shadow(t, 5, 0, 6, 3);
        slate(t, 3, 5, 10, 6);
        shadow(t, 3, 5, 10, 6);
        // the gauge: bars rising toward the right
        int[] bars = {1, 2, 3, 4};
        for (int i = 0; i < 4; i++) for (int k = 0; k < bars[i]; k++) t.set(5 + i * 2, 9 - k, k == bars[i] - 1 ? CYAN3 : CYAN1);
        t.rect(7, 3, 2, 2, CU2);
        t.rect(7, 11, 2, 2, CU2);
        post(t, BACK, true);
        return t;
    }

    // ---- the blocks that stay cubes -------------------------------------------------------------------------------
    /** The Sensor Pedestal's top and bottom: the casing with a small blue display. Its sides are Create's andesite casing. */
    static Tex pedestalTop() {
        Tex t = casing(102);
        slate(t, 4, 4, 8, 8);
        shadow(t, 4, 4, 8, 8);
        for (int y = 6; y <= 9; y += 3) { t.hline(6, 9, y, IN2); }
        t.hline(6, 8, 7, IN1);
        return t;
    }

    /** A circuit face: its sign on a slate tile. */
    static Tex circuitSign(String key, int color) {
        Tex t = casing(key.hashCode());
        slate(t, 2, 2, 12, 12);
        shadow(t, 2, 2, 12, 12);
        glyphs(t, 2, 2, 12, 12, color, key);
        return t;
    }

    // ---- connector, reel stand and reel ---------------------------------------------------------------------------
    /** The connector's atlas; the layout is spelled out in art/Models.java connector(). */
    static Tex connector() {
        Tex t = new Tex();
        // iron foot: top 6x6 at 0,0 and side 6x1 at 0,6
        t.rect(0, 0, 6, 6, IR1);
        t.hline(0, 5, 0, IR2); t.vline(0, 0, 5, IR2);
        t.hline(0, 5, 5, IR0); t.vline(5, 0, 5, IR0);
        t.set(0, 0, IR3); t.set(5, 5, mul(IR0, 0.8));
        t.rect(1, 1, 4, 4, IR0); // in the shed's shadow
        int[] foot = {IR3, IR2, IR2, IR1, IR1, IR0};
        for (int x = 0; x < 6; x++) t.set(x, 6, foot[x]);
        // ceramic sheds: lower side 4x2 at 6,0 and upper side 4x2 at 12,0; lit from the left, darker under the rim
        int[][] shed = {{CE3, CE2, CE2, CE1}, {CE2, CE1, CE1, CE0}};
        for (int y = 0; y < 2; y++) for (int x = 0; x < 4; x++) {
            t.set(6 + x, y, shed[y][x]);
            t.set(12 + x, y, shed[y][x]);
        }
        t.set(12, 0, 0xfbf6ea);
        // waist 2x1 at 10,0 (ceramic in shadow) and copper neck 2x1 at 10,1
        t.set(10, 0, CE1); t.set(11, 0, CE0);
        t.set(10, 1, CU1); t.set(11, 1, CU0);
        // shed top 4x4 at 6,2 and underside 4x4 at 10,2
        t.rect(6, 2, 4, 4, CE2);
        t.hline(6, 9, 2, CE3); t.vline(6, 2, 5, CE3);
        t.hline(7, 9, 5, CE1); t.vline(9, 3, 5, CE1);
        t.set(9, 5, CE0);
        t.rect(10, 2, 4, 4, CE0);
        t.rect(11, 3, 2, 2, mul(CE0, 0.8));
        // copper cap: side 2x1 at 6,6 and top 2x2 at 8,6
        t.set(6, 6, CU3); t.set(7, 6, CU1);
        t.set(8, 6, CU4); t.set(9, 6, CU3); t.set(8, 7, CU3); t.set(9, 7, CU2);
        return t;
    }

    /** Wood grain running down the texture: boards {@code board} pixels wide, a darker seam between them. */
    static void wood(Tex t, int x0, int y0, int w, int h, int board, int seed) {
        for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) {
            int bx = Math.floorMod(x - x0, board);
            double n = blotch(x * 3, y, seed, 5);
            int c = n < 0.3 ? WD2 : n < 0.75 ? WD3 : WD4;
            if (bx == board - 1) c = WD1;
            t.set(x, y, c);
        }
    }

    /** The reel stand's atlas; the layout is spelled out in art/Models.java bigConnector(). */
    static Tex bigConnector() {
        Tex t = new Tex();
        // iron base: top 12x6 at 0,0; long side 12x1 at 0,6; short side 6x1 at 0,7
        t.rect(0, 0, 12, 6, IR1);
        t.hline(0, 11, 0, IR2); t.vline(0, 0, 5, IR2);
        t.hline(0, 11, 5, IR0); t.vline(11, 0, 5, IR0);
        t.set(0, 0, IR3);
        for (int[] r : new int[][] {{4, 1}, {7, 1}, {4, 4}, {7, 4}}) t.set(r[0], r[1], IR3);
        t.rect(0, 1, 2, 4, IR0); t.rect(10, 1, 2, 4, IR0); // under the uprights
        for (int x = 0; x < 12; x++) t.set(x, 6, x == 0 ? IR3 : x < 9 ? IR2 : IR1);
        for (int x = 0; x < 6; x++) t.set(x, 7, x == 0 ? IR2 : x < 5 ? IR1 : IR0);
        // wooden uprights: broad face 4x10 at 12,0 with the axle's iron bearing; narrow faces 2x10 lit at 8,6 and shaded at 10,6
        wood(t, 12, 0, 4, 10, 4, 3);
        t.vline(12, 0, 9, WD4);
        t.rect(13, 2, 2, 2, IR2);
        t.set(13, 2, IR3); t.set(14, 3, IR0);
        t.hline(12, 15, 9, WD1);
        for (int y = 6; y < 16; y++) {
            t.set(8, y, WD4); t.set(9, y, WD3);
            t.set(10, y, WD2); t.set(11, y, WD1);
        }
        t.set(8, 15, WD2); t.set(9, 15, WD1); t.set(10, 15, WD1); t.set(11, 15, WD0);
        // upright top 2x4 at 12,10
        t.rect(12, 10, 2, 4, WD3);
        t.vline(12, 10, 13, WD4);
        // axle 8x2 at 0,8
        t.hline(0, 7, 8, IR3);
        t.hline(0, 7, 9, IR1);
        return t;
    }

    /**
     * The reel's flange: a 14x14 disc of wood in rings round an iron hub, with four bolts that show it turning,
     * and the edge strips in columns 14 and 15. The picture is the same after a quarter turn, as the renderer spins it.
     */
    static Tex reel() {
        Tex t = new Tex();
        for (int y = 0; y < 14; y++) for (int x = 0; x < 14; x++) {
            double d = Math.hypot(x - 6.5, y - 6.5);
            int c = d > 6.6 ? WD0 : d > 5.6 ? WD1 : d > 4.4 ? WD3 : d > 3.2 ? WD2 : WD3;
            if (d < 2.4) c = x + y < 13 ? IR3 : IR2; // the hub
            if (d < 1.1) c = IR0;
            t.set(x, y, c);
        }
        for (int[] bolt : new int[][] {{3, 6}, {7, 3}, {10, 7}, {6, 10}}) t.set(bolt[0], bolt[1], IR1);
        for (int y = 0; y < 16; y++) {
            t.set(14, y, y % 3 == 2 ? WD0 : WD1);
            t.set(15, y, y % 3 == 2 ? WD1 : WD2);
        }
        return t;
    }

    // ---- wires ---------------------------------------------------------------------------------------------------
    // vanilla dye colours (DyeColor.getTextureDiffuseColor), by dye id
    static final int[] DYE = {0xf9fffe, 0xf9801d, 0xc74ebd, 0x3ab3da, 0xfed83d, 0x80c71f, 0xf38baa, 0x474f52,
        0x9d9d97, 0x169c9c, 0x8932b8, 0x3c44aa, 0x835432, 0x5e7c16, 0xb02e26, 0x1d1d21};

    /** The colour a wire of a dye is drawn in; the same formula as WireCoilItem.muted. */
    static int muted(int c) {
        double grey = 0.299 * ch(c, 16) + 0.587 * ch(c, 8) + 0.114 * ch(c, 0);
        return rgb(20 + (ch(c, 16) + (grey - ch(c, 16)) * 0.3) * 0.72, 20 + (ch(c, 8) + (grey - ch(c, 8)) * 0.3) * 0.72,
                20 + (ch(c, 0) + (grey - ch(c, 0)) * 0.3) * 0.72);
    }

    static final int[] MULTI_STRANDS = {14, 4, 13, 11};          // red, yellow, green, blue
    static final int[] BIG_STRANDS = {14, 1, 4, 5, 3, 10};       // red, orange, yellow, lime, light blue, purple

    /**
     * The colour of a twisted bundle at column {@code c}, row {@code r}: two-pixel strands that step one column every
     * two rows, so they run along the wire and wind round it slowly, as twisted wires do.
     */
    static int strand(int[] strands, int c, int r) {
        int wrap = strands.length * 2, k = Math.floorMod(c + Math.floorDiv(r, 2), wrap);
        int color = muted(DYE[strands[k / 2]]);
        // the heavy cable's strands are duller still, so its six colours read as one cable
        if (strands == BIG_STRANDS) color = mix(color, 0x3c3c40, 0.3);
        return k % 2 == 0 ? mix(color, 0xffffff, 0.1) : mul(color, 0.76);
    }

    /**
     * A wire's texture: as wide as the four sides of its square tube and as high, repeating along the wire.
     * The stripes step one column per row and meet across the left and right edges, so they wind round the tube.
     */
    static Tex wire(int[] strands) {
        // a bundle's stripes take two rows a column, so its texture is twice as high as it is wide
        int n = strands == null ? 4 : strands.length * 2, rows = strands == null ? n : 2 * n;
        Tex t = new Tex(n, rows);
        for (int r = 0; r < rows; r++) for (int c = 0; c < n; c++) {
            if (strands != null) t.set(c, r, strand(strands, c, r));
            else {
                // one strand, tinted by the renderer: a faint twist of light and dark greys
                int k = Math.floorMod(c + r, 4);
                t.set(c, r, k == 0 ? 0xc4c4c4 : k == 2 ? 0xffffff : 0xe4e4e4);
            }
        }
        return t;
    }

    /** The wound core of the reel: windings of the big wire three pixels wide, running down the texture. */
    static Tex reelWire() {
        Tex t = new Tex();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = strand(BIG_STRANDS, x % 3, y + x / 3 * 10);
            t.set(x, y, mul(c, x % 3 == 2 ? 0.62 : 0.88)); // wound tight between the flanges, in their shade
        }
        return t;
    }

    // ---- punch card table ----------------------------------------------------------------------------------------
    static Tex tableTop() {
        Tex t = new Tex();
        wood(t, 0, 0, 16, 16, 4, 9);
        t.hline(0, 15, 0, WD4); t.vline(0, 0, 15, WD4);
        t.hline(0, 15, 15, WD1); t.vline(15, 0, 15, WD1);
        t.set(15, 15, WD0);
        // the keypunch stands here: its shadow falls on the boards behind and right of it
        t.shadeRect(2, 4, 13, 10, 0.86);
        t.shadeRect(4, 1, 9, 3, 0.86);
        return t;
    }

    static Tex tableSide() {
        Tex t = new Tex();
        // the desk top's edge 16x2 at 0,0
        for (int x = 0; x < 16; x++) {
            t.set(x, 0, x % 4 == 3 ? WD2 : WD4);
            t.set(x, 1, x % 4 == 3 ? WD0 : WD1);
        }
        // legs 2x10: lit at 0,2 and shaded at 2,2
        for (int y = 2; y < 12; y++) {
            t.set(0, y, WD3); t.set(1, y, WD2);
            t.set(2, y, WD2); t.set(3, y, WD1);
        }
        t.set(0, 2, WD1); t.set(1, 2, WD0); t.set(2, 2, WD0); t.set(3, 2, WD0); // under the top
        t.set(0, 11, WD1); t.set(1, 11, WD0); t.set(2, 11, WD0); t.set(3, 11, WD0); // the feet
        // shelf edge 12x1 at 4,2 and a leg's end 2x2 at 4,4
        for (int x = 4; x < 16; x++) t.set(x, 2, x % 4 == 3 ? WD1 : WD3);
        t.rect(4, 4, 2, 2, WD0);
        return t;
    }

    /** The keypunch's bed, card, keys and the stack of cards on the shelf; layout in art/Models.java table(). */
    static Tex tableMachine() {
        Tex t = new Tex();
        // steel bed 12x9 at 0,0 with two guide rails, and its side 12x1 at 0,9
        t.rect(0, 0, 12, 9, IR2);
        t.hline(0, 11, 0, IR3); t.vline(0, 0, 8, IR3);
        t.hline(0, 11, 8, IR1); t.vline(11, 0, 8, IR1);
        t.hline(1, 10, 1, ST4); t.hline(1, 10, 7, ST4);
        t.rect(0, 3, 12, 3, IR1); // under the bridge
        for (int x = 0; x < 12; x++) t.set(x, 9, x == 0 ? IR3 : x < 10 ? IR1 : IR0);
        // the card 8x5 at 0,10: cream, a cut corner, rows of holes
        t.rect(0, 10, 8, 5, CE3);
        t.hline(0, 7, 14, CE1); t.vline(7, 10, 14, CE1);
        t.set(0, 10, IR1);
        for (int[] hole : new int[][] {{2, 11}, {4, 11}, {5, 11}, {1, 12}, {3, 12}, {6, 12}, {2, 13}, {5, 13}}) t.set(hole[0], hole[1], SL2);
        // keys 8x2 at 8,10 and their side 8x1 at 8,12
        t.rect(8, 10, 8, 2, SL1);
        for (int x = 8; x < 16; x += 2) { t.set(x, 10, CE2); t.set(x + 1, 11, CE1); }
        t.hline(8, 15, 12, SL0);
        // the stack of cards: top 4x6 at 12,0, short side 4x2 at 12,6, long side 6x2 at 8,13
        t.rect(12, 0, 4, 6, CE3);
        t.vline(15, 0, 5, CE1); t.hline(12, 15, 5, CE1);
        t.set(13, 1, SL2); t.set(14, 3, SL2); t.set(13, 4, SL2);
        for (int x = 12; x < 16; x++) { t.set(x, 6, CE2); t.set(x, 7, CE0); }
        for (int x = 8; x < 14; x++) { t.set(x, 13, CE2); t.set(x, 14, CE0); }
        return t;
    }

    /** The punch bridge: bar top 12x3 at 0,0, front 12x1 at 0,3, underside with pins 12x3 at 0,4, pillars at row 7. */
    static Tex tablePunch() {
        Tex t = new Tex();
        t.rect(0, 0, 12, 3, IR2);
        t.hline(0, 11, 0, IR3);
        t.hline(0, 11, 2, IR1);
        t.set(1, 1, IR0); t.set(10, 1, IR0);
        t.rect(4, 1, 4, 1, CU2); // a brass maker's plate
        t.set(4, 1, CU3);
        for (int x = 0; x < 12; x++) t.set(x, 3, x == 0 ? IR3 : x < 10 ? IR1 : IR0);
        t.rect(0, 4, 12, 3, IR0);
        for (int x = 2; x < 10; x++) t.set(x, 5, ST5); // the punch pins
        // pillar broad face 3x2 at 0,7, narrow face 2x2 at 3,7, bar end 3x1 at 5,7
        t.rect(0, 7, 3, 2, IR1); t.vline(0, 7, 8, IR2); t.vline(2, 7, 8, IR0);
        t.set(3, 7, IR2); t.set(4, 7, IR1); t.set(3, 8, IR2); t.set(4, 8, IR1);
        t.hline(5, 7, 7, IR1);
        t.set(5, 7, IR2);
        return t;
    }

    // ---- punch card plates, the card item and the archive --------------------------------------------------------
    static int grey(int g) { return g << 16 | g << 8 | g; }

    /**
     * The card slot of the Punch Card Writer and Reader, and the card that stands in it; layout in art/Models.java cardSlot()
     * and card(). The housing's top with the slot (3x10 at 0,0), its long side (10x2 at 4,0) and its end (3x2 at 4,2) are
     * iron. The card's face (8x4 at 4,5) and its edge (1x8 at 13,5) are near-white greys, as the game tints them with the
     * card's colour; the holes stay dark under any tint.
     */
    static Tex cardSlot() {
        Tex t = new Tex();
        t.rect(0, 0, 3, 10, IR1);
        t.vline(0, 0, 9, IR2); t.hline(0, 2, 0, IR3);
        t.vline(2, 1, 9, IR0);
        t.vline(1, 1, 8, SL0);
        t.set(0, 9, IR1); t.set(1, 9, IR0);
        t.hline(4, 13, 0, IR2); t.hline(4, 13, 1, IR0);
        t.set(4, 0, IR3); t.set(13, 0, IR1);
        t.set(6, 1, CU1); t.set(11, 1, CU1); // two rivets
        t.hline(4, 6, 2, IR2); t.hline(4, 6, 3, IR0);
        t.set(4, 2, IR3);
        t.rect(4, 5, 8, 4, grey(0xf0));
        t.hline(4, 11, 5, grey(0xff));
        t.vline(11, 5, 8, grey(0xd8));
        for (int[] hole : new int[][] {{1, 1}, {3, 1}, {6, 1}, {2, 2}, {4, 2}, {5, 2}, {1, 3}, {6, 3}}) t.set(4 + hole[0], 5 + hole[1], grey(0x4a));
        t.vline(13, 5, 12, grey(0xf8));
        t.set(13, 5, grey(0xff)); t.set(13, 12, grey(0xe0));
        return t;
    }

    /** What a card plate's top shares: the slot housing's footprint along the left side and the leads of its posts. */
    static Tex cardPlate(int seed, int[]... leads) {
        Tex t = plate(seed);
        t.rect(1, 2, 3, 10, IR0);
        shadow(t, 1, 2, 3, 10);
        for (int[] l : leads) t.rect(l[0], l[1], 2, 1, CU2);
        return t;
    }

    /** Punch Card Writer: a red record dot on its tile; Input at the back, Start and Pause in the back corners. */
    static Tex cardWriter() {
        Tex t = cardPlate(131, new int[] {7, 12}, new int[] {13, 12}, new int[] {1, 12});
        slate(t, 6, 3, 9, 9);
        glyphs(t, 7, 4, 7, 7, OUT2, "rec");
        t.set(9, 6, OUT3);
        shadow(t, 6, 3, 9, 9);
        t.rect(4, 7, 2, 1, CU2); // from the slot to the tile
        post(t, BACK, false);
        post(t, LEFT, false);
        post(t, RIGHT, false);
        return t;
    }

    /** Punch Card Reader: a green play triangle on its tile; Period in the centre, the output at the front. */
    static Tex cardReader() {
        Tex t = cardPlate(137, new int[] {7, 12}, new int[] {13, 12}, new int[] {1, 12}, new int[] {7, 3});
        slate(t, 10, 3, 5, 9);
        glyphs(t, 11, 4, 3, 7, BITWISE, "tri");
        shadow(t, 10, 3, 5, 9);
        t.rect(4, 7, 3, 1, CU2); // from the slot to the Period post
        post(t, CENTRE, false);
        post(t, FRONT, true);
        post(t, BACK, false);
        post(t, LEFT, false);
        post(t, RIGHT, false);
        return t;
    }

    static final String[] CARD = {
        "...###########",
        "..##o#o##o##o#",
        ".#o###o#o##o##",
        "##o#o###o#o#o#",
        "#o##o#o####o##",
        "#o#o##o#o#o#o#",
        "###o#o##o#o###",
        "##############",
    };

    /**
     * The Punch Card item, 14x8 with a cut corner. {@code overlay} false gives layer 0, the card in light greys that the
     * game tints with the card's colour; true gives layer 1, never tinted: the punched holes and the shade along the cut.
     */
    static Tex punchCard(boolean overlay) {
        Tex t = new Tex();
        int x0 = 1, y0 = 4, h = CARD.length;
        for (int r = 0; r < h; r++) for (int c = 0; c < 14; c++) {
            char ch = CARD[r].charAt(c);
            if (ch == '.') continue;
            boolean cut = c + r == 3 && r < 3;
            if (overlay) {
                if (ch == 'o') t.set(x0 + c, y0 + r, r > 0 && CARD[r - 1].charAt(c) == 'o' ? SL1 : SL2);
            } else {
                int g = r == h - 1 ? 0xbe : c == 13 ? 0xcc : cut || r == 0 ? 0xff : c == 0 ? 0xf6 : 0xea - (r % 2) * 5;
                t.set(x0 + c, y0 + r, grey(g));
            }
        }
        return t;
    }

    /** The Punch Tape's punched rows, one word each; the gap is the feed track. */
    static final String[] TAPE = {
        "o.oo .o.oo",
        ".oo. o.o.o",
        "oo.o .oo.o",
        "o.o. oo.o.",
    };

    /**
     * The Punch Tape item: a roll across the top with a wide strip hanging from it. {@code overlay} false gives layer 0,
     * the paper in light greys that the game tints with the tape's colour; true gives layer 1, never tinted: the roll's
     * core, the feed holes down the middle and the punched holes in the tracks either side.
     */
    static Tex punchTape(boolean overlay) {
        Tex t = new Tex();
        int[] roll = {0xff, 0xf4, 0xe6, 0xd4, 0xba};
        if (overlay) {
            t.set(2, 3, SL2); // the core, seen in the roll's end
            for (int y = 7; y <= 14; y++) for (int x = 3; x <= 12; x++) {
                if (y % 2 == 0) continue;
                if (x == 7) t.set(x, y, SL4); // the feed track, a small hole on every row
                else if (TAPE[y / 2 - 3].charAt(x - 3) == 'o') t.set(x, y, SL2);
            }
            return t;
        }
        for (int r = 0; r < 5; r++) for (int x = 1; x <= 14; x++) {
            if ((x == 1 || x == 14) && (r == 0 || r == 4)) continue;
            t.set(x, 1 + r, grey(x <= 3 ? Math.min(0xff, roll[r] + 8) - (x == 3 ? 0x24 : 0) : x == 14 ? roll[r] - 0x16 : roll[r]));
        }
        for (int y = 6; y <= 15; y++) for (int x = 2; x <= 13; x++) {
            if (y == 15 && x % 4 == 0) continue; // torn end
            boolean end = y == 15 || y == 14 && x % 4 == 0;
            t.set(x, y, grey(y == 6 ? 0xc4 : end ? 0xbe : x == 13 ? 0xcc : x == 2 ? 0xf6 : 0xea - (y % 2) * 5));
        }
        return t;
    }

    /** A wooden panel: boards running down it, lit along the top and left edges, shaded along the bottom and right ones. */
    static void panel(Tex t, int x0, int y0, int w, int h, int seed) {
        wood(t, x0, y0, w, h, 4, seed);
        t.hline(x0, x0 + w - 1, y0, WD4); t.vline(x0, y0, y0 + h - 1, WD4);
        t.hline(x0, x0 + w - 1, y0 + h - 1, WD1); t.vline(x0 + w - 1, y0, y0 + h - 1, WD1);
        t.set(x0 + w - 1, y0 + h - 1, WD0);
    }

    /** An iron corner bracket with a rivet, two pixels each way, at the panel corner (cx, cy); dx and dy point into the panel. */
    static void bracket(Tex t, int cx, int cy, int dx, int dy) {
        for (int k = 0; k < 3; k++) { t.set(cx + k * dx, cy, IR1); t.set(cx, cy + k * dy, IR1); }
        t.set(cx, cy, IR2);
        t.set(cx + dx, cy + dy, IR0);
    }

    /** The Punch Card Archive's side: 11x16 at 0,0, the cabinet behind its drawers. */
    static Tex archiveSide() {
        Tex t = new Tex();
        panel(t, 0, 0, 11, 16, 151);
        bracket(t, 0, 0, 1, 1); bracket(t, 10, 0, -1, 1); bracket(t, 0, 15, 1, -1); bracket(t, 10, 15, -1, -1);
        return t;
    }

    /** Its top and bottom: 16x11 at 0,0, the front edge first. */
    static Tex archiveTop() {
        Tex t = new Tex();
        panel(t, 0, 0, 16, 11, 157);
        bracket(t, 0, 0, 1, 1); bracket(t, 15, 0, -1, 1); bracket(t, 0, 10, 1, -1); bracket(t, 15, 10, -1, -1);
        return t;
    }

    /** Its back: boards held by two battens. */
    static Tex archiveBack() {
        Tex t = new Tex();
        panel(t, 0, 0, 16, 16, 163);
        for (int y : new int[] {3, 11}) {
            t.hline(1, 14, y, WD4); t.hline(1, 14, y + 1, WD2); t.hline(1, 14, y + 2, WD0);
            t.set(2, y + 1, IR2); t.set(13, y + 1, IR2);
        }
        return t;
    }

    /**
     * The cabinet's front behind the drawers, seen from the front: a frame, the dark opening the upper drawer is pulled
     * out of (14x6 at 1,1) and the one the lower drawer closes (14x6 at 1,9), a rail between them.
     */
    static Tex archiveFront() {
        Tex t = new Tex();
        t.rect(0, 0, 16, 16, WD2);
        t.hline(0, 15, 0, WD4); t.vline(0, 0, 15, WD3);
        t.hline(0, 15, 15, WD1); t.vline(15, 0, 15, WD1);
        t.hline(1, 14, 7, WD3); t.hline(1, 14, 8, WD1);
        for (int y : new int[] {1, 9}) {
            t.rect(1, y, 14, 6, SL0);
            t.hline(1, 14, y, 0x0e0f12);
            t.hline(2, 13, y + 5, SL1);
        }
        return t;
    }

    static final int[] ARCHIVE_CARDS = {-1, 14, -1, 11}; // the drawer's rows of cards, front first: a dye id, or -1 for manila

    /**
     * The archive's drawers; layout in art/Models.java archive(). A drawer's front (14x6 at 0,0) with a brass label holder
     * and an iron pull; the tray's side (4x6 at 0,6), its dark inside (5x6 at 5,6) and its rim (1x4 at 15,6); the pull's top,
     * front and underside (4x1 each at 11,6); the cards seen from above (12x4 at 0,12) and an index tab (3x2 at 12,12).
     */
    static Tex archiveDrawer() {
        Tex t = new Tex();
        t.rect(0, 0, 14, 6, WD3);
        for (int x = 0; x < 14; x++) for (int y = 1; y < 5; y++) if (blotch(x * 3, y, 167, 5) > 0.7) t.set(x, y, WD4);
        t.hline(0, 13, 0, WD4); t.vline(0, 0, 5, WD4);
        t.hline(0, 13, 5, WD1); t.vline(13, 0, 5, WD1);
        t.set(13, 5, WD0);
        t.hline(4, 9, 1, CU3); t.hline(4, 9, 3, CU1);
        t.set(4, 2, CU2); t.set(9, 2, CU1);
        t.hline(5, 8, 2, CE3);
        t.set(6, 2, CE1); t.set(8, 2, CE2);
        t.hline(5, 8, 4, IR2);
        t.set(5, 4, IR3); t.set(8, 4, IR1);
        // tray side
        t.rect(0, 6, 4, 6, WD2);
        t.hline(0, 3, 6, WD4); t.hline(0, 3, 11, WD0);
        t.vline(0, 7, 10, WD3);
        // inside and rim
        t.rect(5, 6, 5, 6, WD0);
        t.hline(5, 9, 6, WD1);
        t.vline(15, 6, 9, WD3);
        t.set(15, 6, WD4);
        // the pull
        t.hline(11, 14, 6, IR3); t.hline(11, 14, 7, IR2); t.hline(11, 14, 8, IR0);
        // cards
        for (int r = 0; r < 4; r++) for (int x = 0; x < 12; x++) {
            int dye = ARCHIVE_CARDS[r];
            int c = dye < 0 ? (r == 0 ? CE3 : CE2) : mix(DYE[dye], CE3, 0.35);
            if (hash(x, r, 173) < 0.18) c = mul(c, 0.9);
            if (x == 0 || x == 11) c = mul(c, 0.82);
            t.set(x, 12 + r, c);
        }
        t.rect(12, 12, 3, 2, CE3);
        t.hline(12, 14, 13, CE2);
        t.set(14, 12, CE2); t.set(14, 13, CE1);
        return t;
    }

    // ---- signal lamp ---------------------------------------------------------------------------------------------
    /** A lamp side: frosted glass in plain greys, which the block's colour tints. It looks the same after a quarter turn. */
    static Tex lampFace() {
        Tex t = new Tex();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int edge = Math.min(Math.min(x, y), Math.min(15 - x, 15 - y));
            double n = 0.6 * blotch(x, y, 83, 4) + 0.4 * hash(x, y, 84);
            int g = edge == 0 ? 0xc6 : edge == 1 ? 0xde : n < 0.3 ? 0xee : n < 0.7 ? 0xf6 : 0xff;
            t.set(x, y, g << 16 | g << 8 | g);
        }
        for (int[] c : new int[][] {{0, 0}, {15, 0}, {0, 15}, {15, 15}}) t.set(c[0], c[1], 0xb4b4b4);
        return t;
    }

    static final int[] LAMP_PINS = {OUT2, BITWISE, IN2, 0xf2f2f2}; // red, green, blue, intensity

    /**
     * The Signal Lamp's socket. The floor (12x12 at 2,2) is drawn as it is seen from the front, with each pin's 2x2 tip
     * where the pin stands: red top left, green top right, blue bottom left, intensity bottom right. The model hides the
     * ring round the floor, which holds the rest: the rim along the top (16x2 at 0,0) and down the left (2x12 at 0,2),
     * outer edge first; the pins' sides (3x2 each at 0,14, tip first); the walls' shade from the opening to the floor,
     * left to right (4x2 at 12,14) and top to bottom (2x4 at 14,2).
     */
    static Tex lampSocket() {
        Tex t = new Tex();
        t.rect(0, 0, 16, 16, IR0);
        t.hline(0, 15, 0, IR3); t.hline(1, 14, 1, IR1);
        t.set(0, 1, IR3); t.set(15, 1, IR3);
        t.vline(0, 2, 13, IR3); t.vline(1, 2, 13, IR1);
        // the floor, darker along the walls
        t.rect(2, 2, 12, 12, SL0);
        t.rect(3, 3, 10, 10, SL1);
        t.rect(7, 7, 2, 2, IR1);
        t.set(7, 7, IR2);
        int[] walls = {IR1, IR0, SL1, SL0};
        for (int k = 0; k < 4; k++) {
            t.vline(12 + k, 14, 15, walls[k]);
            t.hline(14, 15, 2 + k, walls[k]);
        }
        for (int i = 0; i < 4; i++) {
            int c = LAMP_PINS[i], x = 4 + i % 2 * 6, y = 4 + i / 2 * 6;
            // a pad in the pin's colour, so it reads from afar, and the tip
            t.rect(x - 1, y - 1, 4, 4, mul(c, 0.42));
            t.rect(x, y, 2, 2, c);
            t.set(x, y, mix(c, 0xffffff, 0.35));
            t.set(x + 1, y + 1, mul(c, 0.78));
            shadow(t, x, y, 2, 2);
            int u = i * 3;
            t.set(u, 14, c); t.set(u, 15, mul(c, 0.78));
            t.set(u + 1, 14, CU3); t.set(u + 1, 15, CU1);
            t.set(u + 2, 14, CU2); t.set(u + 2, 15, CU0);
        }
        return t;
    }

    // ---- signal contact ------------------------------------------------------------------------------------------
    /**
     * A Signal Contact side: casing round a socket. The model shows the middle 8x8 as the socket's floor, 3 pixels down,
     * and the 2x2 in its centre as the copper tip of the pin that stands there; a paired contact's floor glows round the pin.
     */
    static Tex contactSide(boolean on) {
        Tex t = plate(91);
        // the iron rim of the opening, then the floor in the walls' shadow
        t.rect(3, 3, 10, 10, IR1);
        t.hline(3, 12, 3, IR3); t.vline(3, 3, 12, IR3);
        t.hline(4, 12, 12, IR0); t.vline(12, 4, 12, IR0);
        t.rect(4, 4, 8, 8, SL1);
        t.hline(4, 11, 4, SL0); t.vline(4, 4, 11, SL0);
        t.rect(6, 6, 4, 4, on ? CYAN0 : SL2);
        // the pin's tip is copper either way: only the floor round it lights up
        t.rect(7, 7, 2, 2, CU3);
        t.set(7, 7, CU4);
        t.set(8, 8, CU2);
        return t;
    }

    /** What the contact's sockets hide: a wall (8x3 at 0,0) and a pin's side (2x2 at 8,0), both plain so any turn fits. */
    static Tex contactSocket() {
        Tex t = new Tex();
        for (int y = 0; y < 3; y++) for (int x = 0; x < 8; x++) t.set(x, y, hash(x, y, 93) < 0.3 ? IR0 : IR1);
        t.rect(8, 0, 2, 2, CU1);
        t.set(8, 0, CU2);
        return t;
    }

    /** The contact's pad: a copper plate in a slate bed, the pilot light in its middle; a paired pad has a live cyan rim. */
    static Tex contactPad(boolean on) {
        Tex t = plate(92);
        slate(t, 2, 2, 12, 12);
        t.rect(4, 4, 8, 8, CU2);
        t.hline(4, 11, 4, CU3); t.vline(4, 4, 11, CU3);
        t.hline(4, 11, 11, CU1); t.vline(11, 4, 11, CU1);
        t.set(4, 4, CU4); t.set(11, 11, CU0);
        t.rect(6, 6, 4, 4, SL1);
        for (int i = 3; on && i <= 12; i++) for (int[] p : new int[][] {{i, 3}, {i, 12}, {3, i}, {12, i}}) t.set(p[0], p[1], CYAN2);
        t.rect(7, 7, 2, 2, on ? CYAN2 : CYAN0);
        t.set(7, 7, on ? 0xffffff : CYAN1);
        if (on) t.set(8, 8, CYAN3);
        return t;
    }

    // ---- instruments ---------------------------------------------------------------------------------------------
    // family colours, dark to light: the body of every instrument of the family
    static final int[] DRUMS = {0x6e1a14, 0xa02c20, 0xc84a34, 0xee8a66}, BASS = {0x23246a, 0x3a3aa0, 0x5c5ccc, 0xa2a2f2},
        KEYS = {SL0, SL2, SL3, 0x6a7080}, STRINGS = {0x1c4a2a, 0x2c7040, 0x449a5a, 0x8cd49a}, WIND = {CYAN0, 0x23809a, CYAN1, CYAN3},
        SYNTH = {0x4a1a6a, 0x7430a0, 0xa052d0, 0xd8a2f6}, GUITAR = {0x8a5a10, 0xc48a1c, 0xe8b43a, 0xf8dc86},
        VOICE = {0x842a52, 0xb84474, 0xe0669a, 0xf9b4d0},
        CASING = {IR2, ST1, ST3, ST5}; // the Instrument Casing: bare stone grey, no family yet
    static final int GOLD0 = 0x8a5a14, GOLD1 = 0xc8922a, GOLD2 = 0xf0c84a, GOLD3 = 0xfff0a0;                 // brass and bronze
    static final Object[][] INSTRUMENTS = {
        {"kick_drum", DRUMS}, {"snare_drum", DRUMS}, {"hi_hat", DRUMS}, {"crash_cymbal", DRUMS}, {"synth_bass", BASS}, {"bass_guitar", BASS},
        {"piano", KEYS}, {"organ", KEYS}, {"bells", KEYS}, {"strings", STRINGS}, {"harp", STRINGS}, {"flute", WIND}, {"brass", WIND},
        {"synth_lead", SYNTH}, {"electric_guitar", GUITAR}, {"choir", VOICE},
    };

    /** An instrument's casing in its family's colours: soft blotches in a frame lit from the top left. */
    static Tex body(int[] f, int seed) {
        Tex t = new Tex();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double n = 0.7 * blotch(x, y, seed, 4) + 0.3 * hash(x, y, seed + 1);
            t.set(x, y, n < 0.3 ? mul(f[1], 0.93) : n < 0.75 ? f[1] : mix(f[1], f[2], 0.3));
        }
        for (int i = 0; i < 16; i++) { t.set(i, 0, f[0]); t.set(0, i, f[0]); t.set(i, 15, mul(f[0], 0.8)); t.set(15, i, mul(f[0], 0.8)); }
        for (int i = 1; i < 15; i++) { t.set(i, 1, f[2]); t.set(1, i, f[2]); t.shade(i, 14, 0.82); t.shade(14, i, 0.82); }
        t.set(1, 1, f[3]);
        return t;
    }

    /** A sprite drawn at (2, 2), the corner of the 12x12 field a body leaves for its emblem. */
    static void emblem(Tex t, Map<Character, Integer> key, String... rows) {
        t.blit(sprite(key, rows), 2, 2);
    }

    static final Map<Character, Integer> INK = Map.ofEntries(
        Map.entry('k', SL0), Map.entry('K', SL2), Map.entry('w', CE3), Map.entry('c', CE2), Map.entry('e', CE1), Map.entry('E', CE0),
        Map.entry('G', GOLD3), Map.entry('g', GOLD2), Map.entry('o', GOLD1), Map.entry('O', GOLD0),
        Map.entry('S', 0xe6e9ee), Map.entry('s', ST5), Map.entry('d', ST1), Map.entry('D', IR1), Map.entry('i', IR3),
        Map.entry('B', WD4), Map.entry('b', WD3), Map.entry('n', WD1), Map.entry('N', WD0), Map.entry('m', WD2),
        Map.entry('R', OUT3), Map.entry('r', OUT2), Map.entry('q', OUT1), Map.entry('Q', OUT0),
        Map.entry('f', 0xf2c8a0), Map.entry('F', 0xd09a78), Map.entry('h', 0x5a3a22), Map.entry('y', 0xe8c04a),
        Map.entry('p', 0xf4f4fa), Map.entry('P', 0xb8b8d0), Map.entry('C', CYAN2), Map.entry('a', ARITH));

    /** A screen of a synth: a slate tile {@code h} high at the top of the emblem field. */
    static void screen(Tex t, int h) {
        t.rect(2, 2, 12, h, SL0);
        t.hline(2, 13, 2, IR0); t.vline(2, 2, 1 + h, IR0);
        t.hline(3, 13, 1 + h, SL3); t.vline(13, 3, 1 + h, SL3);
    }

    /** The emblem on an instrument's two sides. The mouth is at the left of one side and the right of the other, so none points anywhere. */
    static Tex instrumentSide(String id, int[] f) {
        Tex t = body(f, id.hashCode());
        switch (id) {
            case "kick_drum" -> emblem(t, INK, // the batter head in its hoop, the beater's patch in the middle
                "....iiii....",
                "..iiwwwwii..",
                ".iwwwwwwwwi.",
                ".iwwwwwwwci.",
                "iwwwwccwwwci",
                "iwwwcKKcwwci",
                "iwwwcKKcwwcD",
                "iwwwwccwwccD",
                ".iwwwwwwwcD.",
                ".iwcwwwcccD.",
                "..DDccccDD..",
                "....DDDD....");
            case "snare_drum" -> emblem(t, INK, // a shallow steel shell under two crossed sticks, the snare wires below
                "B..........B",
                ".B........B.",
                "..B......B..",
                "iiiBiiiiBiii",
                "wwwwBwwBcccc",
                "DDDDDDDDDDDD",
                "SsdSsdSsdSsd",
                "SsdSsdSsdSsd",
                "SsdSsdSsdSsd",
                "iiiiiiiiiiii",
                ".k.k.k.k.k.k",
                "k.k.k.k.k.k.");
            case "hi_hat" -> emblem(t, INK, // two cymbals face to face on a stand
                ".....Sd.....",
                ".....Sd.....",
                "...GGggoo...",
                "GGggggggggoo",
                "............",
                "OOooooooooOO",
                "...OOooOO...",
                ".....Sd.....",
                ".....Sd.....",
                ".....Sd.....",
                "....iSdi....",
                "..ii.Sd.ii..");
            case "crash_cymbal" -> emblem(t, INK, // one big bronze disc with its grooves and bell
                "....gggg....",
                "..ggGGGGgg..",
                ".gGGggggggg.",
                ".gGggooogog.",
                "gGggoGGgogog",
                "gGgoGGggoggo",
                "gGgoGgKgoggo",
                "gggogggooggo",
                ".ggooooogoo.",
                ".ggggggggoo.",
                "..ooggoooo..",
                "....oooo....");
            case "synth_bass" -> { // a slow square wave on a screen, three knobs under it
                screen(t, 8);
                int[] wave = {7, 4, 4, 4, 7, 7, 7, 4, 4, 4};
                for (int i = 0; i < 10; i++) {
                    t.rect(3 + i, wave[i], 1, 2, ARITH);
                    if (i > 0 && wave[i] != wave[i - 1]) t.vline(3 + i, 4, 8, ARITH);
                }
                for (int x : new int[] {3, 7, 11}) { t.rect(x, 11, 2, 2, IR1); t.set(x, 11, ST5); t.set(x + 1, 12, IR0); }
            }
            case "bass_guitar" -> emblem(t, INK, // a long neck with four tuners, a rounded sunburst body
                "....innd....",
                "....innd....",
                "....innd....",
                ".....nn.....",
                ".....nn.....",
                ".....nn.....",
                "..NN.nn.NN..",
                ".NmmbnnbmmN.",
                ".NmbBkkBbmN.",
                ".NmbBkkBbmN.",
                ".NmmbiibmmN.",
                "..NNNNNNNN..");
            case "piano" -> { // an octave of keys under the raised lid
                t.rect(2, 2, 12, 3, SL0);
                t.hline(2, 13, 2, f[3]);
                t.hline(3, 12, 4, GOLD1);
                for (int x = 0; x < 12; x++) for (int y = 5; y < 13; y++) t.set(2 + x, y, x % 2 == 0 ? CE3 : CE2);
                for (int x : new int[] {1, 3, 7, 9}) t.rect(2 + x, 5, 1, 5, SL0);
                t.hline(2, 13, 13, CE0);
            }
            case "organ" -> { // a rank of pipes, the tallest in the middle, on a wooden chest
                int[] top = {5, 3, 2, 4};
                for (int i = 0; i < 4; i++) {
                    int x = 2 + i * 3;
                    t.vline(x, top[i], 11, 0xe6e9ee); t.vline(x + 1, top[i], 11, ST2);
                    t.set(x, top[i], 0xffffff);
                    t.set(x, 9, SL0); t.set(x + 1, 9, SL0); // the pipe's mouth
                    t.vline(x + 2, top[i] + 1, 11, mul(f[1], 0.7));
                }
                t.rect(2, 12, 12, 2, WD2);
                t.hline(2, 13, 12, WD4); t.hline(2, 13, 13, WD0);
            }
            case "bells" -> emblem(t, INK, // a bronze bell and its clapper
                ".....ii.....",
                "....iGgi....",
                "....Ggoo....",
                "...GGggoo...",
                "...Gggggo...",
                "...Gggggo...",
                "..GGgggooo..",
                "..Ggggggoo..",
                ".GGggggggoo.",
                "GGggggggggoO",
                "OOOOOooOOOOO",
                ".....ss.....");
            case "strings" -> emblem(t, INK, // a violin: scroll, neck, a waisted body with two f-holes
                ".....NN.....",
                "....innd....",
                ".....nn.....",
                ".....nn.....",
                "...BbnnbN...",
                "..BbbnnbbN..",
                "..BkbnnbkN..",
                "...BbnnbN...",
                "..BkbnnbkN..",
                ".BbbbwwbbbN.",
                ".BbbbkkbbbN.",
                "..NNNkkNNN..");
            case "harp" -> { // a golden frame, the strings between its neck and its sloping soundboard
                for (int c = 3; c <= 11; c += 2) t.vline(c, 3, c + 1, 0xe6e9ee);
                for (int r = 0; r < 11; r++) { t.set(2 + r, 3 + r, GOLD1); t.set(2 + r, 2 + r, GOLD2); }
                t.hline(2, 13, 2, GOLD2); t.hline(2, 12, 3, GOLD0);
                t.vline(12, 2, 13, GOLD2); t.vline(13, 2, 13, GOLD1);
                t.set(2, 2, GOLD3); t.set(12, 2, GOLD3);
                t.hline(10, 13, 13, GOLD0);
            }
            case "flute" -> emblem(t, INK, // a silver tube held aslant: the lip plate at its head, a row of keys down it
                ".........SS.",
                "........SsSd",
                ".......SKsd.",
                "......Sssd..",
                ".....SsKd...",
                "....Sssd....",
                "...SsKd.....",
                "..Sssd......",
                ".SsKd.......",
                "Sssd........",
                "Ssd.........",
                ".d..........");
            case "brass" -> emblem(t, INK, // a trumpet: mouthpiece, three valves, the flaring bell
                "............",
                "............",
                "....S.S.S...",
                "....g.g.g..G",
                "....g.g.g.Gg",
                "sGGGGGGGGGgo",
                "soooooooooKo",
                "..g.g.g.g.go",
                "..oooooooo.o",
                "............",
                "............",
                "............");
            case "synth_lead" -> { // a fast saw wave on a screen over a strip of keys
                screen(t, 7);
                for (int i = 0; i < 10; i++) {
                    t.set(3 + i, 7 - i % 4, CYAN2);
                    if (i % 4 == 0 && i > 0) t.vline(3 + i, 4, 7, CYAN1);
                }
                for (int x = 0; x < 12; x++) for (int y = 10; y < 14; y++) t.set(2 + x, y, x % 2 == 0 ? CE3 : CE2);
                for (int x : new int[] {1, 3, 7, 9}) t.rect(2 + x, 10, 1, 2, SL0);
            }
            case "electric_guitar" -> emblem(t, INK, // a solid body with two horns, a white pickguard and two pickups
                "....qnn.....",
                "....qnn.....",
                ".....nn.....",
                ".....nn.....",
                ".....nn.....",
                "..r..nn..r..",
                "..rq.nn.rq..",
                ".RrrqnnrrqQ.",
                ".RrpkkkkprQ.",
                ".RrppnnpprQ.",
                ".RrpkkkkpqQ.",
                "..QqqqqqqQ..");
            case "choir" -> emblem(t, INK, // three singers in robes, mouths open, a note over them
                "......k.....",
                "......kk....",
                "......k.k...",
                "....kkk.....",
                "....kk......",
                "hhh.....hhh.",
                "fkf.hhh.fkf.",
                "fQf.fkf.fQf.",
                "ppp.fQf.ppp.",
                "pPppppppPpp.",
                "pPppyyppPpp.",
                "pPppPPppPpp.");
            default -> throw new IllegalArgumentException(id);
        }
        return t;
    }

    /** A disc of {@code r} pixels round the middle of a face; {@code ring} picks each pixel's colour from its distance. */
    static void disc(Tex t, double r, java.util.function.DoubleFunction<Integer> ring) {
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double d = Math.hypot(x - 7.5, y - 7.5);
            if (d <= r) t.set(x, y, x + y < 13 && d > r - 1.2 ? mix(ring.apply(d), 0xffffff, 0.2) : ring.apply(d));
        }
    }

    /** A guitar's body from above: a panel (colours dark to light) under its strings, which cross a pickup {@code h} high at row {@code y} and end at the bridge. */
    static void guitarTop(Tex t, int[] body, int[] strings, int y, int h) {
        t.rect(1, 2, 14, 12, body[1]);
        t.hline(1, 14, 2, body[2]); t.vline(1, 2, 13, body[2]);
        t.hline(1, 14, 13, body[0]); t.vline(14, 2, 13, body[0]);
        t.rect(2, y, 12, h, SL0);
        t.hline(2, 13, 12, IR3);
        for (int x : strings) {
            t.vline(x, 2, 11, ST5);
            t.set(x, y, STEEL); // the pole under the string
        }
    }

    /**
     * An instrument's top and bottom: the instrument seen from above, a different picture for each, so a row of
     * instruments reads from the top as well as from the sides.
     */
    static Tex instrumentTop(String id, int[] f) {
        Tex t = body(f, id.hashCode() + 5);
        switch (id) {
            case "kick_drum" -> { // the big head in its wooden hoop, the beater's patch in the middle
                disc(t, 6.2, d -> d > 5.2 ? WD1 : d > 4.4 ? CE1 : d < 1.6 ? SL3 : d < 3 ? CE3 : CE2);
                for (int[] p : new int[][] {{7, 1}, {8, 14}, {1, 8}, {14, 7}}) t.set(p[0], p[1], ST5);
            }
            case "snare_drum" -> { // a steel hoop, two sticks crossed on the head
                disc(t, 6.2, d -> d > 5.2 ? IR3 : d > 4.4 ? CE1 : CE3);
                for (int i = 2; i <= 13; i++) {
                    t.set(i, i, i < 4 ? CE3 : WD3); t.set(i, 15 - i, i > 11 ? CE3 : WD3);
                    if (i < 13) { t.set(i + 1, i, WD1); t.set(i + 1, 15 - i, WD1); }
                }
                t.set(7, 7, WD4); t.set(8, 7, WD4);
            }
            case "hi_hat" -> { // a small pair of cymbals over the stand's pedal
                t.rect(6, 10, 4, 4, IR3); t.hline(6, 9, 13, IR1); t.vline(9, 10, 13, IR2);
                t.hline(6, 9, 11, IR1);
                // the rim of the lower cymbal shows as a dark ring round the upper one
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    double d = Math.hypot(x - 7.5, y - 5.5);
                    if (d <= 4.4) t.set(x, y, d < 0.8 ? IR1 : d < 1.8 ? GOLD3 : d > 3.5 ? GOLD0 : (int) (d * 1.5) % 2 == 0 ? GOLD2 : GOLD1);
                }
                t.set(9, 3, GOLD3); t.set(10, 2, GOLD3);
            }
            case "crash_cymbal" -> { // one wide cymbal: grooves, the bell and the stand's wing nut
                disc(t, 6.8, d -> d < 1 ? IR1 : d < 2.2 ? GOLD3 : (int) d % 2 == 0 ? GOLD2 : GOLD1);
                for (int i = 2; i < 6; i++) t.set(7 + i, 7 - i, GOLD3); // the light's streak
            }
            case "synth_bass" -> { // a control panel: three knobs over four sliders
                screen(t, 12);
                for (int x : new int[] {3, 7, 11}) { t.rect(x, 3, 2, 2, IR3); t.set(x, 3, ST5); t.set(x + 1, 4, IR1); t.set(x + 1, 3, ARITH); }
                int[] cap = {8, 11, 9, 7};
                for (int i = 0; i < 4; i++) {
                    int x = 3 + i * 3;
                    t.vline(x, 7, 12, SL3);
                    t.set(x, cap[i], ARITH); t.set(x + 1, cap[i], mul(ARITH, 0.7));
                }
            }
            case "bass_guitar" -> guitarTop(t, new int[] {WD0, WD2, WD4}, new int[] {3, 6, 9, 12}, 6, 3); // four thick strings, one wide pickup
            case "piano" -> { // the open case: the iron frame and its strings fanning out
                t.rect(2, 2, 12, 12, SL0);
                t.hline(2, 13, 2, GOLD1); t.hline(2, 13, 13, WD1);
                for (int x = 3; x <= 12; x++) t.vline(x, 3, 12 - (x - 3) * 2 / 3, x % 2 == 1 ? GOLD2 : ST4);
                for (int x = 3; x <= 12; x += 3) t.set(x, 4, IR3);
            }
            case "organ" -> { // the open tops of sixteen pipes in their wooden chest
                t.rect(2, 2, 12, 12, WD1);
                for (int py = 0; py < 4; py++) for (int px = 0; px < 4; px++) {
                    int x = 2 + px * 3, y = 2 + py * 3;
                    t.rect(x, y, 3, 3, ST4);
                    t.set(x, y, 0xffffff); t.set(x + 1, y, 0xe6e9ee); t.set(x, y + 1, 0xe6e9ee);
                    t.set(x + 2, y + 2, ST0); t.set(x + 2, y + 1, ST1); t.set(x + 1, y + 2, ST1);
                    t.set(x + 1, y + 1, SL0);
                }
            }
            case "bells" -> { // a bell from above, hung from a wooden yoke
                disc(t, 5.6, d -> d > 4.5 ? GOLD1 : d > 2.4 ? GOLD2 : GOLD3);
                t.rect(1, 7, 14, 2, WD2);
                t.hline(1, 14, 7, WD4); t.set(1, 8, WD0); t.set(14, 8, WD0);
                t.rect(7, 7, 2, 2, IR1);
            }
            case "strings" -> emblem(t, INK, // a violin from above: strings down the fingerboard, the waist, two f-holes by the bridge
                "..NNNNNNNN..",
                ".NBbSkkSbbN.",
                ".NbbSkkSbbN.",
                "..NbSkkSbN..",
                "...NSkkSN...",
                "...NSkkSN...",
                "..NbSbbSbN..",
                ".NbkSbbSkbN.",
                ".NbknnnnkbN.",
                ".NbbSbbSbbN.",
                ".NbbbkkbbbN.",
                "..NNNNNNNN..");
            case "harp" -> { // strings in a golden frame, the Cs red and the Fs blue, as on a real harp
                t.rect(2, 2, 12, 12, f[0]);
                int[] string = {OUT2, 0xe6e9ee, 0xe6e9ee, IN2, 0xe6e9ee};
                for (int i = 0; i < 5; i++) t.vline(3 + i * 2, 3, 12, string[i]);
                t.hline(2, 13, 2, GOLD2); t.hline(2, 13, 13, GOLD0); t.vline(2, 2, 13, GOLD2);
                t.vline(12, 2, 13, GOLD2); t.vline(13, 2, 13, GOLD1); // the pillar
                t.set(2, 2, GOLD3); t.set(12, 2, GOLD3); t.set(2, 13, GOLD0);
            }
            case "flute" -> emblem(t, INK, // the tube lying across: the lip plate's hole, then a row of keys
                "............",
                "............",
                "............",
                "............",
                ".SSSSSSSSSSS",
                "SsKssisisisd",
                "SsKssKsKsKsd",
                ".ddddddddddd",
                "............",
                "............",
                "............",
                "............");
            case "brass" -> // straight down a trumpet's bell: the flare narrowing to the dark bore
                disc(t, 6.2, d -> d > 5 ? GOLD3 : d > 3.8 ? GOLD2 : d > 2.6 ? GOLD1 : d > 1.4 ? GOLD0 : SL0);
            case "synth_lead" -> { // a keyboard from above: lights and a pitch wheel over the keys
                screen(t, 12);
                t.rect(3, 4, 2, 3, IR3); t.hline(3, 4, 5, CYAN2);
                for (int x = 6; x <= 12; x += 2) { t.set(x, 4, CYAN2); t.set(x, 6, x % 4 == 0 ? CYAN0 : CYAN1); }
                for (int x = 0; x < 12; x++) for (int y = 8; y < 14; y++) t.set(2 + x, y, x % 2 == 0 ? CE3 : CE2);
                for (int x : new int[] {1, 3, 7, 9}) t.rect(2 + x, 8, 1, 4, SL0);
            }
            case "electric_guitar" -> { // six strings and two pickups on a red body, a volume knob in the corner
                guitarTop(t, new int[] {OUT0, OUT1, OUT3}, new int[] {2, 4, 6, 9, 11, 13}, 5, 2);
                t.rect(2, 8, 12, 2, SL0);
                for (int x : new int[] {2, 4, 6, 9, 11, 13}) t.set(x, 8, STEEL);
            }
            case "choir" -> { // a sheet of music: three notes on a staff
                t.rect(3, 2, 10, 12, 0xf4f4fa);
                t.vline(12, 2, 13, 0xb8b8d0); t.hline(3, 12, 13, 0xb8b8d0);
                for (int y = 4; y <= 12; y += 2) t.hline(4, 11, y, 0xb8b8d0);
                for (int[] n : new int[][] {{4, 10}, {7, 8}, {10, 11}}) { // a head and its stem
                    t.set(n[0], n[1], SL0);
                    t.vline(n[0] + 1, n[1] - 4, n[1], SL0);
                }
                t.hline(5, 8, 5, SL0); t.set(8, 4, SL0); // the beam of the first two
            }
            default -> throw new IllegalArgumentException(id);
        }
        return t;
    }

    static final int STEEL = 0xe6e9ee; // the brightest edge of a steel part

    /**
     * An instrument's face with its mouth shut: a steel mouthpiece bolted into the casing. The model lays it over the
     * frame and over the two jaws, which stand one pixel behind it. The upper jaw is the plate at 2,4 (12x2) with three
     * teeth under it (2x4 at 4,6, 8,6 and 12,6), the lower one the plate at 2,10 with its teeth in the gaps (2,6, 6,6 and
     * 10,6). The light over the mouth has the family's colour.
     */
    static Tex instrumentFront(String id, int[] f) {
        Tex t = body(f, id.hashCode() + 9);
        // the bezel round the opening
        t.rect(1, 3, 14, 10, IR1);
        t.hline(1, 14, 3, IR2); t.vline(1, 3, 12, IR2);
        t.hline(1, 14, 12, IR0); t.vline(14, 3, 12, IR0);
        for (int[] p : new int[][] {{1, 3}, {14, 3}, {1, 12}, {14, 12}}) t.set(p[0], p[1], ST4); // bolts
        t.set(7, 3, f[3]); t.set(8, 3, f[2]);
        // the plates, each lit from above
        t.hline(2, 13, 4, ST4); t.hline(2, 13, 5, ST1);
        t.hline(2, 13, 10, ST2); t.hline(2, 13, 11, ST0);
        // the teeth: square bars that mesh, the upper ones bright, the lower ones in their shade
        for (int x = 2; x <= 13; x++) {
            boolean upper = ((x - 2) / 2) % 2 == 1, left = x % 2 == 0;
            for (int y = 6; y <= 9; y++) t.set(x, y, upper ? (left ? STEEL : ST5) : (left ? IR3 : IR2));
            if (upper) t.set(x, 9, left ? ST3 : ST1); // a bright tooth's tip, a dark one's top edge
            else t.set(x, 6, left ? ST1 : IR3);
        }
        return t;
    }

    /**
     * The inside of every instrument's mouth: an iron box with a loudspeaker. The back wall (12x8 at 2,4) is drawn as it
     * is seen through the open mouth, with the speaker's face on it (8x6 at 4,5; the model lifts it two pixels off the
     * wall). The model hides the rest, which holds the walls' shade from the opening to the back wall, left to right
     * (8x2 at 0,14) and top to bottom (2x8 at 14,0), and the speaker's edges: top and bottom (8x2 at 0,0) and its two
     * sides (2x6 at 0,2).
     */
    static Tex instrumentMouth() {
        Tex t = new Tex();
        t.rect(0, 0, 16, 16, SL0);
        t.rect(2, 4, 12, 8, SL1);
        t.hline(2, 13, 4, SL0); t.vline(2, 4, 11, SL0);
        // status lights left of the speaker, cooling slots right of it
        t.set(3, 6, BITWISE); t.set(3, 8, ARITH); t.set(3, 10, OUT2);
        for (int y = 6; y <= 10; y += 2) t.hline(12, 13, y, SL3);
        // the speaker: a frame with a screw in each corner, the cone and its dust cap
        t.rect(4, 5, 8, 6, IR1);
        t.hline(4, 11, 5, IR2); t.hline(4, 11, 10, IR0);
        for (int y = 5; y <= 10; y++) for (int x = 4; x <= 11; x++) {
            double d = Math.hypot((x - 7.5) * 0.8, y - 7.5);
            if (d < 3.1) t.set(x, y, d < 0.9 ? ST2 : d < 1.9 ? SL3 : d < 2.6 ? SL1 : SL2);
        }
        t.set(7, 7, ST5);
        for (int[] p : new int[][] {{4, 5}, {11, 5}, {4, 10}, {11, 10}}) t.set(p[0], p[1], ST1);
        t.hline(0, 7, 0, IR2); t.hline(0, 7, 1, IR1);
        t.vline(0, 2, 7, IR2); t.vline(1, 2, 7, IR0);
        int[] walls = {IR2, IR2, IR1, IR1, IR0, IR0, SL1, SL0};
        for (int k = 0; k < 8; k++) {
            t.vline(k, 14, 15, walls[k]);
            t.hline(14, 15, k, walls[k]);
        }
        return t;
    }

    /**
     * What the jaws hide while the mouth is shut; layout in art/Models.java jaw(). The upper jaw's back (12x6 at 0,0: the
     * plate, then its teeth) and the lower one's (12x6 at 0,6: its teeth, then the plate); a tooth's side (2x4 at 12,0)
     * and its tip (2x2 at 12,4); a plate's end (2x2 at 14,0); a plate's edge between its teeth (12x2 at 0,12) and the
     * edge that goes into the frame (12x2 at 0,14).
     */
    static Tex instrumentJaw() {
        Tex t = new Tex();
        t.rect(0, 0, 16, 16, IR1);
        t.hline(0, 11, 0, IR2); t.hline(0, 11, 11, IR0);
        for (int x = 0; x < 12; x++) t.vline(x, 2, 9, x % 2 == 0 ? IR3 : IR2);
        t.vline(12, 0, 3, ST3); t.vline(13, 0, 3, ST1);
        t.rect(12, 4, 2, 2, ST4); t.hline(12, 13, 5, ST3);
        t.hline(0, 11, 12, IR2); t.hline(0, 11, 13, IR1);
        t.hline(0, 11, 14, IR2); t.hline(0, 11, 15, IR0);
        return t;
    }

    /**
     * The socket in an instrument's back. The floor (12x12 at 2,2) is drawn as it is seen from behind, the pin's 2x2
     * copper tip in its middle on a blue pad, as the pin is an input. The model hides the ring round the floor, which
     * holds the rest: the pin's side as a strip tip first (3x2 at 0,14) and tip on top (2x3 at 0,0); the walls' shade
     * from the opening to the floor, left to right (4x2 at 12,14) and top to bottom (2x4 at 14,2).
     */
    static Tex instrumentSocket() {
        Tex t = new Tex();
        t.rect(0, 0, 16, 16, IR0);
        t.rect(2, 2, 12, 12, SL0);
        t.rect(3, 3, 10, 10, SL1);
        for (int[] p : new int[][] {{4, 4}, {11, 4}, {4, 11}, {11, 11}}) t.set(p[0], p[1], IR2); // screws
        t.rect(5, 5, 6, 6, IN0);
        t.hline(5, 10, 5, IN1); t.vline(5, 5, 10, IN1);
        t.rect(6, 6, 4, 4, mul(IN0, 0.7));
        t.rect(7, 7, 2, 2, CU3);
        t.set(7, 7, CU4); t.set(8, 8, CU2);
        shadow(t, 7, 7, 2, 2);
        int[] walls = {IR1, IR0, SL1, SL0}, pin = {CU4, CU3, CU2}, shade = {CU3, CU1, CU0};
        for (int k = 0; k < 4; k++) {
            t.vline(12 + k, 14, 15, walls[k]);
            t.hline(14, 15, 2 + k, walls[k]);
        }
        for (int k = 0; k < 3; k++) {
            t.set(k, 14, pin[k]); t.set(k, 15, shade[k]);
            t.set(0, k, pin[k]); t.set(1, k, shade[k]);
        }
        return t;
    }

    // ---- items ---------------------------------------------------------------------------------------------------
    /** The spool of a wire coil, seen from the side: two wooden flanges; the wire layer fills the gap between them. */
    static Tex spool(int inset) {
        Tex t = new Tex();
        for (int y : new int[] {1, 12}) {
            t.hline(3 - inset + 1, 12 + inset - 1, y, WD4);
            t.hline(3 - inset, 12 + inset, y + 1, WD3);
            t.hline(3 - inset + 1, 12 + inset - 1, y + 2, WD1);
            t.set(3 - inset, y + 1, WD2);
            t.set(12 + inset, y + 1, WD1);
        }
        // the core shows as a dark line above and below the windings
        t.hline(5 - inset, 10 + inset, 4, WD0);
        t.hline(5 - inset, 10 + inset, 11, WD0);
        return t;
    }

    /**
     * The wound wire of a coil item, between the flanges: rows 4-11, two rows a turn. Grey for the tinted coils
     * ({@code strands} null); a bundle shows each turn as two of its strands twisted together. A loose end hangs on the right.
     */
    static Tex spoolWire(int[] strands, int inset) {
        Tex t = new Tex();
        int x0 = 4 - inset, x1 = 11 + inset;
        for (int y = 4; y <= 11; y++) for (int x = x0; x <= x1; x++) {
            double round = x <= x0 ? 0.74 : x == x0 + 1 ? 1.0 : x >= x1 ? 0.6 : x == x1 - 1 ? 0.74 : 0.88; // lit from the left
            if ((y - 4) % 2 == 1) round *= 0.8; // the underside of each turn
            t.set(x, y, mul(wound(strands, x, y), round));
        }
        for (int[] p : new int[][] {{x1 + 1, 10}, {x1 + 2, 11}, {x1 + 2, 12}, {x1 + 2, 13}}) t.set(p[0], p[1], mul(wound(strands, x1, p[1] - 1), 0.85));
        return t;
    }

    static int wound(int[] strands, int x, int y) {
        if (strands == null) return (x + y) % 3 == 0 ? 0xd8d8d8 : 0xf4f4f4;
        int turn = (y - 4) / 2, twist = Math.floorMod(x + y, 4) / 2;
        return mix(muted(DYE[strands[(turn + twist) % strands.length]]), 0xffffff, 0.1);
    }

    /** Layers stacked as the game draws an item, for the preview sheet only. */
    static Tex stack(Tex... layers) {
        Tex t = new Tex();
        for (Tex l : layers) t.blit(l, 0, 0);
        return t;
    }

    /** A grey layer as the game tints it. */
    static Tex tinted(Tex grey, int color) {
        Tex t = new Tex(grey.w, grey.h);
        for (int y = 0; y < grey.h; y++) for (int x = 0; x < grey.w; x++) if (grey.has(x, y)) {
            int g = grey.get(x, y);
            t.set(x, y, rgb(ch(g, 16) * ch(color, 16) / 255.0, ch(g, 8) * ch(color, 8) / 255.0, ch(g, 0) * ch(color, 0) / 255.0));
        }
        return t;
    }

    /** A sprite from rows of characters; {@code key} pairs each character with its colour, '.' is clear. */
    static Tex sprite(Map<Character, Integer> key, String... rows) {
        Tex t = new Tex(rows[0].length(), rows.length);
        for (int y = 0; y < rows.length; y++) for (int x = 0; x < rows[y].length(); x++) {
            Integer c = key.get(rows[y].charAt(x));
            if (c != null) t.set(x, y, c);
        }
        return t;
    }

    /** The Wire Cutter: steel jaws closed over a copper pivot, red grips. */
    static Tex wireCutter() {
        Map<Character, Integer> key = Map.of('o', IR0, 'S', ST5, 's', IR3, 'd', IR2, 'P', CU2, 'p', CU4, 'R', OUT2, 'r', OUT1, 'k', OUT0);
        return sprite(key,
                "................",
                ".....oo..oo.....",
                "....oSsooSso....",
                "....oSsddsSo....",
                ".....osSSso.....",
                ".....odPpdo.....",
                "....orkddkro....",
                "...oRrkookRro...",
                "...oRro..oRro...",
                "..oRrko..okRro..",
                "..oRro....oRro..",
                "..oRro....oRro..",
                "..oRro....oRro..",
                "..orko....okro..",
                "...oo......oo...",
                "................");
    }

    /** The Portable Signal Reader: a slate handset with a lit screen, two keys and a copper probe on top. */
    static Tex portableReader() {
        Tex t = new Tex();
        t.rect(7, 0, 2, 2, CU2); t.set(7, 0, CU4); t.set(8, 1, CU1);
        t.rect(6, 2, 4, 1, CE2); t.set(9, 2, CE0);
        t.rect(4, 3, 8, 12, SL2);
        t.vline(4, 3, 14, SL4); t.hline(4, 11, 3, SL4);
        t.vline(11, 3, 14, SL0); t.hline(4, 11, 14, SL0);
        t.set(4, 3, SL3); t.set(11, 14, SL0);
        t.clear(4, 14); t.clear(11, 14); t.clear(4, 3); t.clear(11, 3);
        // the screen with a row of digits
        t.rect(5, 5, 6, 5, 0x0f1a14);
        t.hline(5, 10, 5, SL0);
        for (int[] p : new int[][] {{6, 6}, {6, 7}, {6, 8}, {8, 6}, {9, 6}, {9, 7}, {8, 8}, {9, 8}, {8, 7}}) t.set(p[0], p[1], 0x5fe08a);
        t.set(6, 6, 0xb6f7c8);
        // keys
        t.rect(5, 11, 2, 2, OUT1); t.set(5, 11, OUT2);
        t.rect(9, 11, 2, 2, IN1); t.set(9, 11, IN2);
        return t;
    }

    // ---- sheets --------------------------------------------------------------------------------------------------
    static void sheet(String file, int cols, List<String> names) throws Exception {
        int scale = 8, cell = 16 * scale + 8, rows = (names.size() + cols - 1) / cols;
        BufferedImage sheet = new BufferedImage(cols * cell, rows * cell, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < sheet.getHeight(); y++) for (int x = 0; x < sheet.getWidth(); x++) sheet.setRGB(x, y, 0xff59636f);
        int n = 0;
        for (String name : names) {
            Tex t = ALL.get(name);
            int ox = n % cols * cell + 4, oy = n / cols * cell + 4;
            for (int y = 0; y < Math.min(16, t.h) * scale; y++) for (int x = 0; x < Math.min(16, t.w) * scale; x++) {
                int c = t.has(x / scale, y / scale) ? t.get(x / scale, y / scale) : ((x / 4 + y / 4) & 1) == 0 ? 0x6c7682 : 0x626c78;
                sheet.setRGB(ox + x, oy + y, 0xff000000 | c);
            }
            n++;
        }
        ImageIO.write(sheet, "png", new File(file));
    }

    public static void main(String[] a) throws Exception {
        for (Object[] g : GATES) {
            String name = (String) g[0];
            String[] keys = Arrays.stream(g, 2, g.length).map(Object::toString).toArray(String[]::new);
            put("block/signal_" + name, gate(name, (Integer) g[1], keys));
        }
        put("block/signal_gate", emptyGate());
        put("block/plate_bottom", casing(3));
        put("block/plate_parts", plateParts());
        put("block/signal_emitter", emitter());
        put("block/reader", reader());
        put("block/signal_decoder", decoder(false));
        put("block/signal_decoder_on", decoder(true));
        put("block/redstone_encoder", redstoneEncoder());
        put("block/block_encoder", blockEncoder());
        put("block/sensor_pedestal_top", pedestalTop());
        put("block/signal_gearbox_arrow", gearboxArrow());
        Object[][] signs = {{"spiral", LOGIC}, {"eye", TIMER}, {"crown", ARITH}, {"key", BITWISE}, {"flame", OUT2}, {"wave", MEMORY}};
        for (Object[] g : signs) put("block/circuit_sign_" + g[0], circuitSign((String) g[0], (Integer) g[1]));

        put("block/connector", connector());
        put("block/big_wire_connector", bigConnector());
        put("block/big_wire_reel", reel());
        put("block/big_wire_reel_wire", reelWire());
        put("entity/wire", wire(null));
        put("entity/multi_wire", wire(MULTI_STRANDS));
        put("entity/big_wire", wire(BIG_STRANDS));
        put("block/punch_card_table_top", tableTop());
        put("block/punch_card_table_side", tableSide());
        put("block/punch_card_table_machine", tableMachine());
        put("block/punch_card_table_punch", tablePunch());
        put("block/punch_card_slot", cardSlot());
        put("block/punch_card_writer", cardWriter());
        put("block/punch_card_reader", cardReader());
        put("block/punch_card_archive_side", archiveSide());
        put("block/punch_card_archive_top", archiveTop());
        put("block/punch_card_archive_back", archiveBack());
        put("block/punch_card_archive_front", archiveFront());
        put("block/punch_card_archive_drawer", archiveDrawer());
        put("block/signal_lamp", lampFace());
        put("block/signal_lamp_socket", lampSocket());
        for (boolean on : new boolean[] {false, true}) {
            put("block/signal_contact_side" + (on ? "_on" : ""), contactSide(on));
            put("block/signal_contact_pad" + (on ? "_on" : ""), contactPad(on));
        }
        put("block/signal_contact_socket", contactSocket());
        put("block/instrument_socket", instrumentSocket());
        put("block/instrument_mouth", instrumentMouth());
        put("block/instrument_jaw", instrumentJaw());
        for (Object[] i : INSTRUMENTS) {
            String id = (String) i[0];
            int[] family = (int[]) i[1];
            put("block/" + id + "_front", instrumentFront(id, family));
            put("block/" + id + "_side", instrumentSide(id, family));
            put("block/" + id + "_top", instrumentTop(id, family));
        }
        // the Instrument Casing: a blank instrument, no emblem on its sides and no picture on its top
        put("block/instrument_casing_front", instrumentFront("instrument_casing", CASING));
        put("block/instrument_casing_side", body(CASING, "instrument_casing".hashCode()));
        put("block/instrument_casing_top", body(CASING, "instrument_casing".hashCode() + 5));
        put("item/wire_coil", spool(0));
        put("item/wire_coil_wire", spoolWire(null, 0));
        put("item/multi_wire_coil_wire", spoolWire(MULTI_STRANDS, 0));
        put("item/big_wire_coil", spool(1));
        put("item/big_wire_coil_wire", spoolWire(BIG_STRANDS, 1));
        put("item/portable_signal_reader", portableReader());
        put("item/wire_cutter", wireCutter());
        put("item/signal_punch_card", punchCard(false));
        put("item/signal_punch_card_overlay", punchCard(true));
        // the card as the game shows it: manila when it is not dyed, then a few dyes
        put("preview/punch_card_manila", stack(tinted(punchCard(false), 0xe8d8a8), punchCard(true)));
        for (int dye : new int[] {14, 3, 5, 15}) put("preview/punch_card_" + dye, stack(tinted(punchCard(false), DYE[dye]), punchCard(true)));
        put("item/punch_tape", punchTape(false));
        put("item/punch_tape_overlay", punchTape(true));
        put("preview/punch_tape_manila", stack(tinted(punchTape(false), 0xe8d8a8), punchTape(true)));
        for (int dye : new int[] {14, 3, 15}) put("preview/punch_tape_" + dye, stack(tinted(punchTape(false), DYE[dye]), punchTape(true)));

        for (int dye : new int[] {14, 0, 15, 11}) put("preview/coil_" + dye, stack(spool(0), tinted(spoolWire(null, 0), muted(DYE[dye]))));
        put("preview/coil_multi", stack(spool(0), spoolWire(MULTI_STRANDS, 0)));
        put("preview/coil_big", stack(spool(1), spoolWire(BIG_STRANDS, 1)));

        new File("build").mkdirs();
        for (var e : ALL.entrySet()) {
            if (e.getKey().startsWith("preview/")) continue;
            File f = new File(ROOT + e.getKey() + ".png");
            f.getParentFile().mkdirs();
            ImageIO.write(e.getValue().image(), "png", f);
        }
        List<String> names = new ArrayList<>(ALL.keySet());
        sheet("build/textures-gates.png", 10, names.stream().filter(n -> n.contains("signal_") && !n.contains("emitter") && !n.contains("decoder") && !n.contains("lamp") && !n.contains("contact")).toList());
        List<String> parts = List.of("block/instrument_socket", "block/instrument_mouth", "block/instrument_jaw");
        List<String> instruments = new ArrayList<>();
        for (String part : new String[] {"_front", "_side", "_top"}) instruments.add("block/instrument_casing" + part);
        for (Object[] i : INSTRUMENTS) for (String part : new String[] {"_front", "_side", "_top"}) instruments.add("block/" + i[0] + part);
        names.removeAll(instruments);
        names.removeAll(parts);
        sheet("build/textures-instruments.png", 6, instruments);
        sheet("build/textures-instrument-parts.png", 3, parts);
        sheet("build/textures-devices.png", 8, names.stream().filter(n -> n.startsWith("block/") && (!n.contains("signal_") || n.contains("emitter") || n.contains("decoder") || n.contains("lamp") || n.contains("contact"))).toList());
        sheet("build/textures-items.png", 8, names.stream().filter(n -> !n.startsWith("block/")).toList());
        System.out.println(ALL.size() + " textures");
    }
}
