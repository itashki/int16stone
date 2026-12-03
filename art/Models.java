import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the models that are built from boxes: the plates (gates and signal devices, with their blockstates),
 * the connector, the big connector and its reel, the Punch Card Table, the Punch Card Archive, the Signal Lamp and
 * the Signal Contact (with its blockstate) and the instruments and the Instrument Casing (body, jaws, item models and blockstates).
 * Run from the repo root: java art/Models.java
 * This file is the editable source of those models; it stands in for their .bbmodel files. Textures: art/Textures.java.
 */
public class Models {
    static final String ASSETS = "src/main/resources/assets/int16stone/";
    static final String[] GATES = {"add", "subtract", "multiply", "divide", "modulo", "and", "or", "xor", "not", "nor", "nand", "equal",
        "implies", "greater", "greater_equal", "less", "less_equal", "not_equal", "bit_and", "bit_or", "bit_xor", "bit_not",
        "shift_left", "shift_right", "sr_latch", "d_flip_flop", "t_flip_flop", "timer", "random", "delay", "bit_split", "bit_merge"};
    static final List<String> ONE_INPUT = List.of("not", "bit_not", "t_flip_flop", "bit_merge"), THREE_INPUTS = List.of("timer");

    // ---- a small model writer ------------------------------------------------------------------------------------
    static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "");
    }

    /** One box of a model. A face's UV rectangle starts at (u, v) and is as large as the face, so one pixel stays one pixel. */
    static final class Box {
        final double x0, y0, z0, x1, y1, z1;
        final Map<String, String> faces = new LinkedHashMap<>();

        Box(double x0, double y0, double z0, double x1, double y1, double z1) {
            this.x0 = x0; this.y0 = y0; this.z0 = z0; this.x1 = x1; this.y1 = y1; this.z1 = z1;
        }

        /** The face's size in pixels, as it is seen from outside. */
        double[] size(String dir) {
            return switch (dir) {
                case "up", "down" -> new double[] {x1 - x0, z1 - z0};
                case "north", "south" -> new double[] {x1 - x0, y1 - y0};
                default -> new double[] {z1 - z0, y1 - y0};
            };
        }

        Box face(String dir, String tex, double u, double v, String... more) {
            double[] s = size(dir);
            return uv(dir, tex, u, v, u + s[0], v + s[1], more);
        }

        /** {@code more}: "cull" culls the face against the neighbour on its side; "tint" lets the block's colour tint it; a number rotates the texture. */
        Box uv(String dir, String tex, double u0, double v0, double u1, double v1, String... more) {
            StringBuilder b = new StringBuilder("\"" + dir + "\": {\"uv\": [" + num(u0) + ", " + num(v0) + ", " + num(u1) + ", " + num(v1)
                    + "], \"texture\": \"" + tex + "\"");
            for (String m : more) {
                b.append(m.equals("cull") ? ", \"cullface\": \"" + dir + "\"" : m.equals("tint") ? ", \"tintindex\": 0" : ", \"rotation\": " + m);
            }
            faces.put(dir, b.append("}").toString());
            return this;
        }

        /** The face takes the part of the texture that lies over it, as the game maps a face without UVs: a cube's side stays one picture. */
        Box auto(String dir, String tex, String... more) {
            return switch (dir) {
                case "up" -> uv(dir, tex, x0, z0, x1, z1, more);
                case "down" -> uv(dir, tex, x0, 16 - z1, x1, 16 - z0, more);
                case "north" -> uv(dir, tex, 16 - x1, 16 - y1, 16 - x0, 16 - y0, more);
                case "south" -> uv(dir, tex, x0, 16 - y1, x1, 16 - y0, more);
                case "west" -> uv(dir, tex, z0, 16 - y1, z1, 16 - y0, more);
                default -> uv(dir, tex, 16 - z1, 16 - y1, 16 - z0, 16 - y0, more);
            };
        }

        /** The four upright faces from one spot of the texture. */
        Box sides(String tex, double u, double v, String... more) {
            for (String d : new String[] {"north", "east", "south", "west"}) face(d, tex, u, v, more);
            return this;
        }

        String json() {
            return "    {\"from\": [" + num(x0) + ", " + num(y0) + ", " + num(z0) + "], \"to\": [" + num(x1) + ", " + num(y1) + ", " + num(z1)
                    + "], \"faces\": {" + String.join(", ", faces.values()) + "}}";
        }
    }

    static void write(String path, String text) throws Exception {
        File f = new File(path);
        f.getParentFile().mkdirs();
        Files.writeString(f.toPath(), text.endsWith("\n") ? text : text + "\n");
    }

    /** A block model: {@code textures} are "key", "path" pairs; {@code head} is extra top-level JSON such as a display block. */
    static void model(String name, String parent, String head, List<Box> boxes, String... textures) throws Exception {
        StringBuilder b = new StringBuilder("{\n  \"parent\": \"" + parent + "\",\n");
        if (head != null) b.append("  ").append(head).append(",\n");
        b.append("  \"textures\": {");
        for (int i = 0; i < textures.length; i += 2) b.append(i > 0 ? ", " : "").append("\"" + textures[i] + "\": \"" + textures[i + 1] + "\"");
        b.append("}");
        if (!boxes.isEmpty()) {
            b.append(",\n  \"elements\": [\n");
            for (int i = 0; i < boxes.size(); i++) b.append(boxes.get(i).json()).append(i < boxes.size() - 1 ? ",\n" : "\n");
            b.append("  ]");
        }
        write(ASSETS + "models/block/" + name + ".json", b.append("\n}").toString());
    }

    static String tex(String name) {
        return "int16stone:block/" + name;
    }

    // ---- plates --------------------------------------------------------------------------------------------------
    // post centres for a plate facing north, as in PostSpot
    static final int[] FRONT = {8, 2}, BACK = {8, 14}, LEFT = {2, 14}, RIGHT = {14, 14}, CENTRE = {8, 8};

    /** The plate: its top is the block's own texture, the rest comes from the shared parts. */
    static Box plate() {
        return new Box(0, 0, 0, 16, 2, 16).face("up", "#top", 0, 0).face("down", "#bottom", 0, 0, "cull")
                .face("north", "#parts", 0, 8, "cull").face("east", "#parts", 0, 8, "cull")
                .face("south", "#parts", 0, 8, "cull").face("west", "#parts", 0, 8, "cull");
    }

    /** A post: 2x2, from the plate up to pixel 6. {@code out} picks the red-banded side. */
    static Box post(int[] at, boolean out) {
        return new Box(at[0] - 1, 2, at[1] - 1, at[0] + 1, 6, at[1] + 1).sides("#parts", out ? 2 : 0, 0).face("up", "#parts", 4, 0);
    }

    /** A tile raised one pixel over the plate; its top shows the plate texture under it, its edges the slate strips. */
    static Box tile(int x0, int z0, int x1, int z1) {
        return new Box(x0, 2, z0, x1, 3, z1).face("up", "#top", x0, z0)
                .uv("north", "#parts", 0, 6, x1 - x0, 7).uv("west", "#parts", 0, 6, z1 - z0, 7)
                .uv("south", "#parts", 0, 7, x1 - x0, 8).uv("east", "#parts", 0, 7, z1 - z0, 8);
    }

    /** A plate's model; its top texture has the block's name unless {@code top} says otherwise. */
    static void plateModel(String name, String top, List<Box> boxes) throws Exception {
        model(name, "int16stone:block/plate", null, boxes, "top", tex(top), "parts", tex("plate_parts"),
                "bottom", tex("plate_bottom"), "particle", tex(top));
    }

    static List<Box> gateBoxes(String gate) {
        List<Box> boxes = new ArrayList<>(List.of(plate(), tile(1, 4, 15, 12), post(FRONT, true)));
        if (ONE_INPUT.contains(gate) || THREE_INPUTS.contains(gate)) boxes.add(post(BACK, false));
        if (!ONE_INPUT.contains(gate)) {
            boxes.add(post(LEFT, false));
            boxes.add(post(RIGHT, false));
        }
        return boxes;
    }

    static final String FACING = "{\n  \"variants\": {\n    \"facing=north\": {\"model\": \"M\"},\n    \"facing=east\": {\"model\": \"M\", \"y\": 90},\n"
            + "    \"facing=south\": {\"model\": \"M\", \"y\": 180},\n    \"facing=west\": {\"model\": \"M\", \"y\": 270}\n  }\n}";
    static final String PLAIN = "{\n  \"variants\": {\n    \"\": {\"model\": \"M\"}\n  }\n}";

    static void blockstate(String id, String template) throws Exception {
        write(ASSETS + "blockstates/" + id + ".json", template.replace("M", "int16stone:block/" + id));
    }

    /** The card slot's iron housing along the plate's left side; the slot itself is painted on its top. */
    static Box cardSlot() {
        return new Box(1, 2, 2, 4, 4, 12).face("up", "#card", 0, 0).face("west", "#card", 4, 0).face("east", "#card", 4, 0)
                .face("north", "#card", 4, 2).face("south", "#card", 4, 2);
    }

    /** The card standing in the slot. The block's colour (the card's dye) tints every face of it. */
    static Box card() {
        return new Box(2, 4, 3, 3, 8, 11).face("west", "#card", 4, 5, "tint").face("east", "#card", 4, 5, "tint")
                .face("up", "#card", 13, 5, "tint").face("north", "#card", 13, 5, "tint").face("south", "#card", 13, 5, "tint");
    }

    /** A plate that holds a punch card: the models {@code id} and {@code id_card}, and a blockstate of facing x card. */
    static void cardPlate(String id, List<Box> parts) throws Exception {
        for (boolean card : new boolean[] {false, true}) {
            List<Box> boxes = new ArrayList<>(List.of(plate(), cardSlot()));
            boxes.addAll(parts);
            if (card) boxes.add(card());
            model(id + (card ? "_card" : ""), "int16stone:block/plate", null, boxes, "top", tex(id), "parts", tex("plate_parts"),
                    "bottom", tex("plate_bottom"), "card", tex("punch_card_slot"), "particle", tex(id));
        }
        String[] facing = {"north", "east", "south", "west"};
        StringBuilder b = new StringBuilder("{\n  \"variants\": {");
        for (int i = 0; i < 8; i++) {
            b.append(i > 0 ? ",\n" : "\n").append("    \"card=" + (i >= 4) + ",facing=" + facing[i % 4] + "\": {\"model\": \"int16stone:block/"
                    + id + (i >= 4 ? "_card" : "") + "\"" + (i % 4 > 0 ? ", \"y\": " + i % 4 * 90 : "") + "}");
        }
        write(ASSETS + "blockstates/" + id + ".json", b.append("\n  }\n}").toString());
    }

    static void plates() throws Exception {
        // the parent of every plate model: how a thin plate sits in the inventory, a hand, a frame and on the ground
        write(ASSETS + "models/block/plate.json", "{\n  \"parent\": \"minecraft:block/block\",\n  \"display\": {\n"
                + "    \"gui\": {\"rotation\": [60, 0, 0], \"translation\": [0, 4.5, 0], \"scale\": [0.95, 0.95, 0.95]},\n"
                + "    \"ground\": {\"rotation\": [0, 0, 0], \"translation\": [0, 3, 0], \"scale\": [0.5, 0.5, 0.5]},\n"
                + "    \"fixed\": {\"rotation\": [-90, 0, 0], \"translation\": [0, 0, -7], \"scale\": [1, 1, 1]},\n"
                + "    \"thirdperson_righthand\": {\"rotation\": [75, 45, 0], \"translation\": [0, 4, 2], \"scale\": [0.375, 0.375, 0.375]},\n"
                + "    \"firstperson_righthand\": {\"rotation\": [0, 45, 0], \"translation\": [0, 5.5, 0], \"scale\": [0.33, 0.33, 0.33]},\n"
                + "    \"firstperson_lefthand\": {\"rotation\": [0, 225, 0], \"translation\": [0, 5.5, 0], \"scale\": [0.33, 0.33, 0.33]}\n  }\n}");

        for (String gate : GATES) {
            String id = "signal_" + gate;
            plateModel(id, id, gateBoxes(gate));
            blockstate(id, FACING);
        }
        plateModel("signal_gate", "signal_gate", List.of(plate()));
        blockstate("signal_gate", PLAIN);

        plateModel("signal_emitter", "signal_emitter", List.of(plate(), tile(3, 3, 13, 13), post(CENTRE, true)));
        blockstate("signal_emitter", PLAIN);

        plateModel("reader", "reader", List.of(plate(), post(FRONT, false)));
        blockstate("reader", FACING);

        // the decoder lights up while it gives out power
        for (String on : new String[] {"", "_on"}) {
            plateModel("signal_decoder" + on, "signal_decoder" + on, List.of(plate(), tile(4, 4, 12, 12), post(CENTRE, false)));
        }
        StringBuilder power = new StringBuilder("{\n  \"variants\": {\n    \"power=0\": {\"model\": \"int16stone:block/signal_decoder\"}");
        for (int p = 1; p <= 15; p++) power.append(",\n    \"power=" + p + "\": {\"model\": \"int16stone:block/signal_decoder_on\"}");
        write(ASSETS + "blockstates/signal_decoder.json", power.append("\n  }\n}").toString());

        plateModel("redstone_encoder", "redstone_encoder", List.of(plate(), tile(4, 4, 12, 12), post(CENTRE, true)));
        blockstate("redstone_encoder", PLAIN);

        // the sensor on the front edge looks at the block the encoder reads
        Box sensor = new Box(5, 2, 0, 11, 5, 3).face("up", "#parts", 0, 10).face("north", "#parts", 6, 10)
                .face("south", "#parts", 0, 10).face("east", "#parts", 12, 10).face("west", "#parts", 12, 10);
        plateModel("block_encoder", "block_encoder", List.of(plate(), tile(3, 5, 13, 11), sensor, post(BACK, true)));
        blockstate("block_encoder", FACING);

        // the card plates: a slot along the left side, and a second model with a card standing in it
        cardPlate("punch_card_writer", List.of(tile(6, 3, 15, 12), post(BACK, false), post(LEFT, false), post(RIGHT, false)));
        cardPlate("punch_card_reader", List.of(tile(10, 3, 15, 12), post(LEFT, false), post(RIGHT, false), post(BACK, false),
                post(CENTRE, false), post(FRONT, true)));

        // the Sensor Pedestal stays a cube: Create's casing with the mod's own top
        write(ASSETS + "models/block/sensor_pedestal.json", "{\n  \"parent\": \"minecraft:block/cube_column\",\n  \"textures\": {\n"
                + "    \"end\": \"int16stone:block/sensor_pedestal_top\",\n    \"side\": \"create:block/andesite_casing\"\n  }\n}");
    }

    // ---- connector ------------------------------------------------------------------------------------------------
    /**
     * The connector, standing on the block below (facing up): an iron foot, two ceramic sheds and a copper cap whose top
     * is the block's centre, where the wires meet. The item gets its own display block: the post is small and sits at the
     * bottom of its cube, so the cube's default transforms leave it out of the hand and off-centre in a frame.
     */
    static void connector() throws Exception {
        List<Box> boxes = List.of(
                new Box(5, 0, 5, 11, 1, 11).face("up", "#0", 0, 0).face("down", "#0", 0, 0, "cull").sides("#0", 0, 6),
                new Box(6, 1, 6, 10, 3, 10).sides("#0", 6, 0).face("up", "#0", 6, 2),
                new Box(7, 3, 7, 9, 4, 9).sides("#0", 10, 0),
                new Box(6, 4, 6, 10, 6, 10).sides("#0", 12, 0).face("up", "#0", 6, 2).face("down", "#0", 10, 2),
                new Box(7, 6, 7, 9, 7, 9).sides("#0", 10, 1),
                new Box(7, 7, 7, 9, 8, 9).sides("#0", 6, 6).face("up", "#0", 8, 6));
        String display = "\"display\": {\n"
                + "    \"gui\": {\"rotation\": [30, 225, 0], \"translation\": [0, 5, 0], \"scale\": [1.45, 1.45, 1.45]},\n"
                + "    \"ground\": {\"rotation\": [0, 0, 0], \"translation\": [0, 4, 0], \"scale\": [0.7, 0.7, 0.7]},\n"
                + "    \"fixed\": {\"rotation\": [0, 0, 0], \"translation\": [0, 5.5, 0], \"scale\": [1.4, 1.4, 1.4]},\n"
                + "    \"thirdperson_righthand\": {\"rotation\": [60, 45, 0], \"translation\": [0, 4.5, 1.5], \"scale\": [0.6, 0.6, 0.6]},\n"
                + "    \"firstperson_righthand\": {\"rotation\": [0, 45, 0], \"translation\": [0, 4, 0], \"scale\": [0.55, 0.55, 0.55]},\n"
                + "    \"firstperson_lefthand\": {\"rotation\": [0, 225, 0], \"translation\": [0, 4, 0], \"scale\": [0.55, 0.55, 0.55]}\n  }";
        model("connector", "minecraft:block/block", display, boxes, "0", tex("connector"), "particle", tex("connector"));
    }

    // ---- big wire connector and its reel -------------------------------------------------------------------------
    /** The reel stand (facing up, axle along x): an iron base, two wooden uprights and the axle. Shapes: ConnectorBlock.BIG_*. */
    static void bigConnector() throws Exception {
        Box base = new Box(2, 0, 5, 14, 1, 11).face("up", "#0", 0, 0).face("down", "#0", 0, 0, "cull")
                .face("north", "#0", 0, 6).face("south", "#0", 0, 6).face("east", "#0", 0, 7).face("west", "#0", 0, 7);
        List<Box> boxes = new ArrayList<>(List.of(base));
        for (int x : new int[] {2, 12}) {
            boxes.add(new Box(x, 1, 6, x + 2, 11, 10).face("west", "#0", 12, 0).face("east", "#0", 12, 0)
                    .face("north", "#0", 8, 6).face("south", "#0", 10, 6).face("up", "#0", 12, 10));
        }
        boxes.add(new Box(4, 7, 7, 12, 9, 9).face("north", "#0", 0, 8).face("south", "#0", 0, 8)
                .uv("up", "#0", 0, 8, 8, 10).uv("down", "#0", 0, 8, 8, 10));
        String display = "\"display\": {\n"
                + "    \"gui\": {\"rotation\": [30, 225, 0], \"translation\": [0, 2.5, 0], \"scale\": [0.95, 0.95, 0.95]},\n"
                + "    \"fixed\": {\"rotation\": [0, 0, 0], \"translation\": [0, 2.5, 0], \"scale\": [0.9, 0.9, 0.9]},\n"
                + "    \"firstperson_righthand\": {\"rotation\": [0, 45, 0], \"translation\": [0, 3, 0], \"scale\": [0.5, 0.5, 0.5]},\n"
                + "    \"firstperson_lefthand\": {\"rotation\": [0, 225, 0], \"translation\": [0, 3, 0], \"scale\": [0.5, 0.5, 0.5]}\n  }";
        model("big_wire_connector", "minecraft:block/block", display, boxes, "0", tex("big_wire_connector"), "particle", tex("big_wire_connector"));

        // The reel: two wooden flanges, each a rough disc of five slabs, and the wound core between them.
        // A flange's flat faces show one 14x14 disc picture; a slab takes the part of it that it covers.
        List<Box> reel = new ArrayList<>();
        int[][] slabs = {{1, 15, 5, 11}, {3, 13, 3, 5}, {3, 13, 11, 13}, {5, 11, 1, 3}, {5, 11, 13, 15}}; // y0, y1, z0, z1
        for (int x : new int[] {4, 11}) for (int[] q : slabs) {
            Box b = new Box(x, q[0], q[2], x + 1, q[1], q[3]);
            b.uv("west", "#0", q[2] - 1, 15 - q[1], q[3] - 1, 15 - q[0]).uv("east", "#0", 15 - q[3], 15 - q[1], 15 - q[2], 15 - q[0]);
            // the rim is one pixel of the wood's edge strip
            b.uv("north", "#0", 14, 0, 15, q[1] - q[0]).uv("south", "#0", 14, 0, 15, q[1] - q[0]);
            b.uv("up", "#0", 15, 0, 16, q[3] - q[2]).uv("down", "#0", 15, 0, 16, q[3] - q[2]);
            reel.add(b);
        }
        // the core's windings run round the axle, so their texture runs down each face
        reel.add(new Box(5, 3, 3, 11, 13, 13).face("up", "#1", 0, 0).face("down", "#1", 6, 0).face("north", "#1", 0, 0).face("south", "#1", 6, 0));
        model("big_wire_reel", "minecraft:block/block", null, reel, "0", tex("big_wire_reel"), "1", tex("big_wire_reel_wire"), "particle", tex("big_wire_reel"));
    }

    // ---- punch card table ----------------------------------------------------------------------------------------
    /**
     * The Punch Card Table, its front toward north: a wooden desk with a shelf of cards, and on it a keypunch,
     * a steel bed with a card under the punch bridge and a row of keys along the front edge. Shape: CardDeskBlock.
     */
    static void table() throws Exception {
        List<Box> boxes = new ArrayList<>();
        for (int[] leg : new int[][] {{1, 1}, {13, 1}, {1, 13}, {13, 13}}) {
            boxes.add(new Box(leg[0], 0, leg[1], leg[0] + 2, 10, leg[1] + 2).face("north", "#side", 0, 2).face("west", "#side", 0, 2)
                    .face("south", "#side", 2, 2).face("east", "#side", 2, 2).face("down", "#side", 4, 4, "cull"));
        }
        // the shelf and the stack of cards on it
        boxes.add(new Box(2, 2, 2, 14, 3, 14).face("up", "#top", 2, 2).face("down", "#top", 2, 2).sides("#side", 4, 2));
        boxes.add(new Box(5, 3, 5, 9, 5, 11).face("up", "#machine", 12, 0).face("north", "#machine", 12, 6).face("south", "#machine", 12, 6)
                .face("east", "#machine", 8, 13).face("west", "#machine", 8, 13));
        // the desk top
        boxes.add(new Box(0, 10, 0, 16, 12, 16).face("up", "#top", 0, 0).face("down", "#top", 0, 0).sides("#side", 0, 0, "cull"));
        // the keypunch: bed, card, bridge and keys
        boxes.add(new Box(2, 12, 4, 14, 13, 13).face("up", "#machine", 0, 0).face("north", "#machine", 0, 9).face("south", "#machine", 0, 9)
                .uv("east", "#machine", 0, 9, 9, 10).uv("west", "#machine", 0, 9, 9, 10));
        boxes.add(new Box(4, 13, 6, 12, 13.25, 11).face("up", "#machine", 0, 10)
                .uv("north", "#machine", 0, 10, 8, 10.25).uv("south", "#machine", 0, 14.75, 8, 15)
                .uv("east", "#machine", 7.75, 10, 8, 15).uv("west", "#machine", 0, 10, 0.25, 15));
        for (int x : new int[] {2, 12}) {
            boxes.add(new Box(x, 13, 7, x + 2, 15, 10).face("north", "#punch", 3, 7).face("south", "#punch", 3, 7)
                    .face("east", "#punch", 0, 7).face("west", "#punch", 0, 7));
        }
        boxes.add(new Box(2, 15, 7, 14, 16, 10).face("up", "#punch", 0, 0).face("down", "#punch", 0, 4)
                .face("north", "#punch", 0, 3).face("south", "#punch", 0, 3).uv("east", "#punch", 5, 7, 8, 8).uv("west", "#punch", 5, 7, 8, 8));
        boxes.add(new Box(4, 12, 1, 12, 13, 3).face("up", "#machine", 8, 10).face("north", "#machine", 8, 12).face("south", "#machine", 8, 12)
                .uv("east", "#machine", 8, 12, 10, 13).uv("west", "#machine", 8, 12, 10, 13));
        model("punch_card_table", "minecraft:block/block", null, boxes, "top", tex("punch_card_table_top"), "side", tex("punch_card_table_side"),
                "machine", tex("punch_card_table_machine"), "punch", tex("punch_card_table_punch"), "particle", tex("punch_card_table_top"));
        blockstate("punch_card_table", FACING);
    }

    // ---- punch card archive --------------------------------------------------------------------------------------
    /**
     * The Punch Card Archive, its front toward north: a wooden filing cabinet (0..16 x 0..16 x 5..16) with two drawers.
     * The upper one (1..15 x 9..15 x 0..5) is pulled out and full of cards, the lower one is shut. The block's shape follows these boxes.
     * The drawer texture's layout is spelled out in art/Textures.java archiveDrawer().
     */
    static void archive() throws Exception {
        String d = "#drawer";
        List<Box> boxes = new ArrayList<>();
        boxes.add(new Box(0, 0, 5, 16, 16, 16).auto("north", "#front").auto("south", "#back", "cull")
                .face("east", "#side", 0, 0, "cull").face("west", "#side", 0, 0, "cull")
                .face("up", "#top", 0, 0, "cull").face("down", "#top", 0, 0, "cull"));
        // the shut drawer: its front and the pull
        boxes.add(new Box(1, 1, 4, 15, 7, 5).face("north", d, 0, 0).uv("up", d, 0, 0, 14, 1).uv("down", d, 0, 5, 14, 6)
                .uv("east", d, 13, 0, 14, 6).uv("west", d, 0, 0, 1, 6));
        boxes.add(new Box(6, 2, 3, 10, 3, 4).face("up", d, 11, 6).face("north", d, 11, 7).face("down", d, 11, 8)
                .uv("east", d, 14, 7, 15, 8).uv("west", d, 11, 7, 12, 8));
        // the open drawer: front, two sides, floor, the cards and two index tabs
        boxes.add(new Box(1, 9, 0, 15, 15, 1).face("north", d, 0, 0, "cull").uv("up", d, 0, 0, 14, 1).uv("down", d, 0, 5, 14, 6)
                .uv("east", d, 13, 0, 14, 6).uv("west", d, 0, 0, 1, 6).uv("south", d, 5, 6, 10, 12));
        boxes.add(new Box(1, 9, 1, 2, 15, 5).face("west", d, 0, 6).face("up", d, 15, 6).uv("east", d, 5, 6, 9, 12).uv("down", d, 5, 8, 6, 12));
        boxes.add(new Box(14, 9, 1, 15, 15, 5).face("east", d, 0, 6).face("up", d, 15, 6).uv("west", d, 5, 6, 9, 12).uv("down", d, 5, 8, 6, 12));
        boxes.add(new Box(2, 9, 1, 14, 10, 5).uv("down", d, 5, 8, 10, 12));
        boxes.add(new Box(2, 10, 1, 14, 14, 5).face("up", d, 0, 12));
        for (int[] tab : new int[][] {{4, 2}, {9, 4}}) {
            boxes.add(new Box(tab[0], 14, tab[1], tab[0] + 3, 15, tab[1] + 1).uv("north", d, 12, 12, 15, 13).uv("south", d, 12, 12, 15, 13)
                    .uv("up", d, 12, 13, 15, 14).uv("east", d, 14, 13, 15, 14).uv("west", d, 12, 13, 13, 14));
        }
        model("punch_card_archive", "minecraft:block/block", null, boxes, "front", tex("punch_card_archive_front"),
                "back", tex("punch_card_archive_back"), "side", tex("punch_card_archive_side"), "top", tex("punch_card_archive_top"),
                "drawer", tex("punch_card_archive_drawer"), "particle", tex("punch_card_archive_side"));
        blockstate("punch_card_archive", FACING);
    }

    // ---- signal lamp ---------------------------------------------------------------------------------------------
    /**
     * The Signal Lamp, its socket toward north: a cube whose five lamp sides the block's colour tints, and a socket
     * 12x12 and 4 deep in the sixth with four pins on its floor (SignalLampBlock has their places). The blockstate
     * turns the model without uvlock. The socket texture's layout is spelled out in art/Textures.java lampSocket().
     */
    static void lamp() throws Exception {
        String[] lit = {"tint", "cull"};
        Box back = new Box(0, 0, 4, 16, 16, 16).auto("north", "#socket");
        for (String d : new String[] {"south", "up", "down", "east", "west"}) back.auto(d, "#lamp", lit);
        // the frame round the socket: its rim, its lamp sides and the socket's walls, lighter toward the opening
        Box top = new Box(0, 14, 0, 16, 16, 4).uv("north", "#socket", 0, 0, 16, 2, "cull").uv("down", "#socket", 14, 6, 16, 2);
        Box bottom = new Box(0, 0, 0, 16, 2, 4).uv("north", "#socket", 0, 2, 16, 0, "cull").uv("up", "#socket", 14, 2, 16, 6);
        Box west = new Box(0, 2, 0, 2, 14, 4).uv("north", "#socket", 2, 2, 0, 14, "cull").uv("east", "#socket", 16, 14, 12, 16);
        Box east = new Box(14, 2, 0, 16, 14, 4).uv("north", "#socket", 0, 2, 2, 14, "cull").uv("west", "#socket", 12, 14, 16, 16);
        for (String d : new String[] {"up", "east", "west"}) top.auto(d, "#lamp", lit);
        for (String d : new String[] {"down", "east", "west"}) bottom.auto(d, "#lamp", lit);
        west.auto("west", "#lamp", lit);
        east.auto("east", "#lamp", lit);
        List<Box> boxes = new ArrayList<>(List.of(back, top, bottom, west, east));
        // the pins: red, green, blue, intensity. A pin's tip is painted on the floor under it, its side is a 3x2 strip, tip first
        int[][] pins = {{11, 11}, {5, 11}, {11, 5}, {5, 5}};
        for (int i = 0; i < 4; i++) {
            int x = pins[i][0], y = pins[i][1], u = i * 3;
            boxes.add(new Box(x - 1, y - 1, 1, x + 1, y + 1, 4).auto("north", "#socket")
                    .uv("west", "#socket", u, 14, u + 3, 16).uv("east", "#socket", u + 3, 14, u, 16)
                    .uv("up", "#socket", u, 14, u + 3, 16, "90").uv("down", "#socket", u, 14, u + 3, 16, "270"));
        }
        model("signal_lamp", "minecraft:block/block", null, boxes, "lamp", tex("signal_lamp"), "socket", tex("signal_lamp_socket"),
                "particle", tex("signal_lamp"));
    }

    static final String[][] FACE = {{"west", "east"}, {"down", "up"}, {"north", "south"}}; // [axis][0 toward minus, 1 toward plus]

    /** A box on the contact's side at the {@code sign} end of {@code axis}: p and q run along the next two axes, d is the depth from that side. */
    static Box sideBox(int axis, int sign, double p0, double q0, double p1, double q1, double d0, double d1) {
        double[] lo = new double[3], hi = new double[3];
        lo[(axis + 1) % 3] = p0; hi[(axis + 1) % 3] = p1;
        lo[(axis + 2) % 3] = q0; hi[(axis + 2) % 3] = q1;
        lo[axis] = sign > 0 ? 16 - d1 : d0; hi[axis] = sign > 0 ? 16 - d0 : d1;
        return new Box(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]);
    }

    /**
     * The Signal Contact, its pad toward north. Each other side is a frame round a socket 8x8 and 3 deep, with a 2x2
     * pin on its floor whose tip is 1 pixel inside the side: SignalContactBlockEntity.TIP puts the wires there. The
     * side texture lies over frame, floor and tip alike; walls and pin sides come from signal_contact_socket. The
     * paired model swaps in the lit textures. The blockstate turns the model like the lamp's.
     */
    static void contact() throws Exception {
        List<Box> boxes = new ArrayList<>(List.of(new Box(0, 0, 0, 16, 16, 16).auto("north", "#pad", "cull")));
        for (int[] side : new int[][] {{0, 1}, {0, -1}, {1, 1}, {1, -1}, {2, 1}}) {
            int axis = side[0], sign = side[1];
            String out = FACE[axis][sign > 0 ? 1 : 0];
            String[] p = FACE[(axis + 1) % 3], q = FACE[(axis + 2) % 3];
            // the frame's four bars: the side itself and the socket wall each bar turns inward
            boxes.add(sideBox(axis, sign, 0, 12, 16, 16, 0, 3).auto(out, "#side", "cull").uv(q[0], "#socket", 0, 0, 8, 3));
            boxes.add(sideBox(axis, sign, 0, 0, 16, 4, 0, 3).auto(out, "#side", "cull").uv(q[1], "#socket", 0, 0, 8, 3));
            boxes.add(sideBox(axis, sign, 0, 4, 4, 12, 0, 3).auto(out, "#side", "cull").uv(p[1], "#socket", 0, 0, 8, 3));
            boxes.add(sideBox(axis, sign, 12, 4, 16, 12, 0, 3).auto(out, "#side", "cull").uv(p[0], "#socket", 0, 0, 8, 3));
            boxes.add(sideBox(axis, sign, 4, 4, 12, 12, 3, 4).auto(out, "#side")); // the floor
            Box pin = sideBox(axis, sign, 7, 7, 9, 9, 1, 3).auto(out, "#side");
            for (String d : new String[] {p[0], p[1], q[0], q[1]}) pin.uv(d, "#socket", 8, 0, 10, 2);
            boxes.add(pin);
        }
        String[][] turns = {{"north", ""}, {"south", ", \"y\": 180"}, {"east", ", \"y\": 90"}, {"west", ", \"y\": 270"},
            {"down", ", \"x\": 90"}, {"up", ", \"x\": 270"}};
        StringBuilder b = new StringBuilder("{\n  \"variants\": {\n");
        for (String on : new String[] {"", "_on"}) {
            String name = "signal_contact" + on;
            // the lit model only swaps textures: its parent has the boxes
            model(name, on.isEmpty() ? "minecraft:block/block" : tex("signal_contact"), null, on.isEmpty() ? boxes : List.of(),
                    "particle", tex("signal_contact_side" + on), "side", tex("signal_contact_side" + on),
                    "pad", tex("signal_contact_pad" + on), "socket", tex("signal_contact_socket"));
            for (String[] t : turns) {
                b.append("    \"connected=" + !on.isEmpty() + ",facing=" + t[0] + "\": {\"model\": \"" + tex(name) + "\"" + t[1] + "}")
                        .append(on.isEmpty() || t != turns[5] ? ",\n" : "\n");
            }
        }
        write(ASSETS + "blockstates/signal_contact.json", b.append("  }\n}").toString());
        write(ASSETS + "models/item/signal_contact.json", "{\"parent\": \"int16stone:block/signal_contact\"}");
    }

    // ---- instruments ---------------------------------------------------------------------------------------------
    static final String[] INSTRUMENTS = {"kick_drum", "snare_drum", "hi_hat", "crash_cymbal", "synth_bass", "bass_guitar", "piano", "organ",
        "bells", "strings", "harp", "flute", "brass", "synth_lead", "electric_guitar", "choir"};

    /**
     * An instrument's body, its mouth toward north: a slab (z 8..12) between two frames. The front frame leaves the mouth
     * open (x 2..14, y 4..12, 8 deep), the back one the socket (x 2..14, y 2..14, 4 deep) with one 2x2 pin on its floor
     * whose tip is at z 15. A loudspeaker (x 4..12, y 5..11) stands two pixels off the mouth's back wall. The front
     * texture lies over the frame and the closed jaws alike; the sides lend their outer two pixels to the rim of the
     * socket. Wall, speaker and pin strips: art/Textures.java instrumentMouth() and instrumentSocket().
     */
    static List<Box> instrumentBody() {
        List<Box> boxes = new ArrayList<>();
        Box slab = new Box(0, 0, 8, 16, 16, 12).auto("north", "#mouth").auto("south", "#socket");
        // the mouth's frame; its inner faces darken from the opening to the back wall
        Box top = new Box(0, 12, 0, 16, 16, 8).auto("north", "#front", "cull").uv("down", "#mouth", 14, 8, 16, 0);
        Box bottom = new Box(0, 0, 0, 16, 4, 8).auto("north", "#front", "cull").uv("up", "#mouth", 14, 0, 16, 8);
        Box west = new Box(0, 4, 0, 2, 12, 8).auto("north", "#front", "cull").uv("east", "#mouth", 8, 14, 0, 16);
        Box east = new Box(14, 4, 0, 16, 12, 8).auto("north", "#front", "cull").uv("west", "#mouth", 0, 14, 8, 16);
        // the socket's frame
        Box backTop = new Box(0, 14, 12, 16, 16, 16).auto("south", "#side", "cull").uv("down", "#socket", 14, 2, 16, 6);
        Box backBottom = new Box(0, 0, 12, 16, 2, 16).auto("south", "#side", "cull").uv("up", "#socket", 14, 6, 16, 2);
        Box backWest = new Box(0, 2, 12, 2, 14, 16).auto("south", "#side", "cull").uv("east", "#socket", 12, 14, 16, 16);
        Box backEast = new Box(14, 2, 12, 16, 14, 16).auto("south", "#side", "cull").uv("west", "#socket", 16, 14, 12, 16);
        for (Box b : new Box[] {slab, top, bottom, west, east, backTop, backBottom, backWest, backEast}) {
            if (b.y1 == 16) b.auto("up", "#top", "cull");
            if (b.y0 == 0) b.auto("down", "#top", "cull");
            if (b.x0 == 0) b.auto("west", "#side", "cull");
            if (b.x1 == 16) b.auto("east", "#side", "cull");
            boxes.add(b);
        }
        // the pin: its tip is painted on the floor under it, its sides are strips with the tip toward the opening
        boxes.add(new Box(7, 7, 12, 9, 9, 15).auto("south", "#socket")
                .uv("west", "#socket", 3, 14, 0, 16).uv("east", "#socket", 0, 14, 3, 16)
                .uv("up", "#socket", 0, 3, 2, 0).uv("down", "#socket", 0, 0, 2, 3));
        // the loudspeaker on the mouth's back wall
        boxes.add(new Box(4, 5, 6, 12, 11, 8).auto("north", "#mouth").face("up", "#mouth", 0, 0).face("down", "#mouth", 0, 0)
                .face("west", "#mouth", 0, 2).face("east", "#mouth", 0, 2));
        return boxes;
    }

    /**
     * A jaw, closed: a steel plate with three square teeth. The upper plate fills x 2..14, y 10..12, z 1..3 and its teeth
     * hang from it (2 wide, y 6..10, at x 2, 6 and 10); the lower plate fills y 4..6 and its teeth stand in the gaps (x 4,
     * 8 and 12), so the shut jaws fill the mouth. They stand one pixel behind the front, so the renderer can slide them
     * apart: the upper jaw up to 3 pixels up, the lower one 3 down, into the solid frame above and below the mouth,
     * which hides the plates and the roots of the teeth. No face is culled.
     * Backs, edges and tooth sides: art/Textures.java instrumentJaw().
     */
    static List<Box> jaw(boolean upper) {
        List<Box> boxes = new ArrayList<>();
        boxes.add(new Box(2, upper ? 10 : 4, 1, 14, upper ? 12 : 6, 3).auto("north", "#front")
                .face("south", "#jaw", 0, upper ? 0 : 10).face("west", "#jaw", 14, 0).face("east", "#jaw", 14, 0)
                .face(upper ? "down" : "up", "#jaw", 0, 12).face(upper ? "up" : "down", "#jaw", 0, 14));
        for (int x = upper ? 2 : 4; x < 14; x += 4) {
            boxes.add(new Box(x, 6, 1, x + 2, 10, 3).auto("north", "#front").face("south", "#jaw", x - 2, upper ? 2 : 6)
                    .face("west", "#jaw", 12, 0).face("east", "#jaw", 12, 0).face(upper ? "down" : "up", "#jaw", 12, 4));
        }
        return boxes;
    }

    static void instruments() throws Exception {
        String block = "minecraft:block/block";
        String[] shared = {"socket", tex("instrument_socket"), "mouth", tex("instrument_mouth")};
        String[] jawTex = {"jaw", tex("instrument_jaw")};
        List<Box> closed = new ArrayList<>(instrumentBody());
        closed.addAll(jaw(true));
        closed.addAll(jaw(false));
        // the parents hold the boxes and the shared textures; an instrument's models only name its own textures
        model("instrument", block, null, instrumentBody(), shared);
        model("instrument_jaw_upper", block, null, jaw(true), jawTex);
        model("instrument_jaw_lower", block, null, jaw(false), jawTex);
        model("instrument_closed", block, null, closed, "socket", shared[1], "mouth", shared[3], "jaw", jawTex[1]); // the item
        for (String id : INSTRUMENTS) {
            String[] own = {"front", tex(id + "_front"), "side", tex(id + "_side"), "top", tex(id + "_top"), "particle", tex(id + "_side")};
            model(id, tex("instrument"), null, List.of(), own);
            for (String jaw : new String[] {"_jaw_upper", "_jaw_lower"}) {
                model(id + jaw, tex("instrument" + jaw), null, List.of(), "front", own[1], "particle", own[7]);
            }
            StringBuilder item = new StringBuilder("{\n  \"parent\": \"" + tex("instrument_closed") + "\",\n  \"textures\": {");
            for (int i = 0; i < own.length; i += 2) item.append(i > 0 ? ", " : "").append("\"" + own[i] + "\": \"" + own[i + 1] + "\"");
            write(ASSETS + "models/item/" + id + ".json", item.append("}\n}").toString());
            blockstate(id, FACING);
        }
        // the Instrument Casing: a blank instrument whose jaws never open, so they are part of its one model
        String casing = "instrument_casing";
        model(casing, tex("instrument_closed"), null, List.of(), "front", tex(casing + "_front"), "side", tex(casing + "_side"),
                "top", tex(casing + "_top"), "particle", tex(casing + "_side"));
        write(ASSETS + "models/item/" + casing + ".json", "{\n  \"parent\": \"" + tex(casing) + "\"\n}");
        blockstate(casing, FACING);
    }

    public static void main(String[] a) throws Exception {
        contact();
        lamp();
        plates();
        connector();
        bigConnector();
        table();
        archive();
        instruments();
        System.out.println("models written");
    }
}
