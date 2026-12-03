package com.int16stone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Signal Circuit's design and runtime state. Pure logic with no Minecraft types; see docs/plans/signal-circuit.md.
 * A wire end is a node index (>= 0) or a terminal: -s-1 for the terminal of sign s (input terminal as a source,
 * output terminal as a sink).
 */
public final class Circuit {
    public enum CircuitSign { SPIRAL, EYE, CROWN, KEY, FLAME, WAVE }

    public static final int MAX_NODES = 64, MAX_WIRES = 256, LIMIT = 2048, MAX_TIMER = GateOp.MAX_TIMER;
    private static final int NONE = SignalNetwork.NONE, SIGNS = CircuitSign.values().length, CH = SignalNetwork.CHANNELS;
    private static final long LONG_AGO = Long.MIN_VALUE / 2;

    /** A gate ({@code op}) or an emitter. A node with neither came from an unknown kind and is dropped by {@link #sanitize}. */
    public static final class Node {
        public GateOp op;
        public boolean emitter;
        public int id = -1, x, y, value;
        /** A gate's settings, one per input: what the input reads while nothing is wired to it (see {@link GateOp#defaults}). */
        public int[] settings = new int[0];
        public int output = NONE;
        public long last = LONG_AGO;
        public GateOp.State st = new GateOp.State();

        /** From an NBT kind: a {@link GateOp} name or EMITTER; anything else gives a node that sanitize drops. */
        public static Node of(String kind) {
            Node n = new Node();
            if ("EMITTER".equals(kind)) n.emitter = true;
            else for (GateOp o : GateOp.values()) if (o.inCircuit() && o.name().equals(kind)) n.op = o;
            if (n.op != null) n.settings = n.op.defaults();
            return n;
        }

        public String kind() { return emitter ? "EMITTER" : op.name(); }

        void reset() {
            output = NONE;
            last = LONG_AGO;
            st = new GateOp.State();
        }
    }

    public record Wire(int from, int to, int port, int channel) {}

    /** Face ({@code Direction} ordinal) to sign ordinal; several faces may share a sign. */
    public final int[] signs = {0, 1, 2, 3, 4, 5};
    public final List<Node> nodes = new ArrayList<>();
    /** The name a player gave the circuit, "" for none; a blueprint saved from it takes it. At most {@link #MAX_NAME} chars. */
    public String name = "";
    public static final int MAX_NAME = 50;
    /** The next node id; never goes back, so a deleted node's id is not reused. */
    public int nextId;
    public List<Wire> wires = new ArrayList<>();
    /** Runtime output per sign and channel (NONE = no signal). */
    final int[][] out = new int[SIGNS][CH];

    public Circuit() {
        for (int[] o : out) Arrays.fill(o, NONE);
    }

    public int[][] outputs() {
        int[][] c = new int[SIGNS][];
        for (int s = 0; s < SIGNS; s++) c[s] = out[s].clone();
        return c;
    }

    /** Clears all runtime state (outputs, memory, hold timers). */
    public void reset() {
        nodes.forEach(Node::reset);
        for (int[] o : out) Arrays.fill(o, NONE);
    }

    /** Copies the runtime state of every node that has the same id and kind in {@code old}, and its terminal outputs. */
    public void keepRuntime(Circuit old) {
        for (Node n : nodes)
            for (Node o : old.nodes)
                if (o.id == n.id && o.kind().equals(n.kind())) {
                    n.output = o.output;
                    n.last = o.last;
                    n.st = o.st;
                }
        for (int s = 0; s < SIGNS; s++) out[s] = old.out[s].clone();
    }

    /** Per node (same order as {@code nodes}) its id and runtime fields, plus the flattened terminal outputs. */
    public record Runtime(int[] ids, int[] output, long[] last, int[] q, boolean[] prev, int[] out) {}

    public Runtime runtime() {
        int n = nodes.size();
        Runtime r = new Runtime(new int[n], new int[n], new long[n], new int[n], new boolean[n], Arrays.stream(out).flatMapToInt(Arrays::stream).toArray());
        for (int i = 0; i < n; i++) {
            Node o = nodes.get(i);
            r.ids[i] = o.id;
            r.output[i] = o.output;
            r.last[i] = o.last;
            r.q[i] = o.st.q;
            r.prev[i] = o.st.prev;
        }
        return r;
    }

    /** Applies only runtime state: touches no node, wire, sign or id, and skips ids this circuit lacks. */
    public void applyRuntime(Runtime r) {
        int n = Math.min(Math.min(r.ids.length, r.output.length), Math.min(Math.min(r.last.length, r.q.length), r.prev.length));
        for (int i = 0; i < n; i++)
            for (Node o : nodes)
                if (o.id == r.ids[i]) {
                    o.output = r.output[i] == NONE ? NONE : int16(r.output[i]);
                    o.last = r.last[i];
                    o.st.q = r.q[i] == NONE ? NONE : int16(r.q[i]);
                    o.st.prev = r.prev[i];
                }
        for (int i = 0; i < r.out.length && i < SIGNS * CH; i++) out[i / CH][i % CH] = r.out[i] == NONE ? NONE : int16(r.out[i]);
    }

    /**
     * Settles the circuit for this game time. {@code inputs[sign][channel]} is what each input terminal reads.
     * Returns true if a DIVIDE or MODULO has a real 0 on its divisor (the block must explode).
     */
    public boolean tick(int[][] inputs, long time, GateOp.Overflow mode) {
        changed = false;
        // each node's input wires, found once: a scan of every wire per node and pass cost a full circuit a millisecond per tick
        Wire[][] feeds = new Wire[nodes.size()][];
        for (Wire w : wires) {
            if (w.to < 0 || w.to >= feeds.length || nodes.get(w.to).op == null) continue;
            if (feeds[w.to] == null) feeds[w.to] = new Wire[nodes.get(w.to).op.inputs()];
            if (w.port >= 0 && w.port < feeds[w.to].length) feeds[w.to][w.port] = w;
        }
        boolean again = true;
        // every node changes at most once per time, so this ends; the bound is a safety net
        for (int pass = 0; again && pass <= nodes.size() + 1; pass++) {
            again = false;
            for (int i = 0; i < nodes.size(); i++) {
                Node n = nodes.get(i);
                int out;
                if (n.emitter) out = n.value;
                else {
                    int[] in = nodeInputs(n, feeds[i], inputs);
                    if (n.op.explodes(in)) return true;
                    int q = n.st.q;
                    boolean prev = n.st.prev;
                    int rev = n.st.rev;
                    out = n.op.eval(in, n.st, time, mode);
                    if (q != n.st.q || prev != n.st.prev || rev != n.st.rev) changed = true;
                }
                if (out == n.output || (n.last <= time && time - n.last < 2)) continue; // a future stamp (copied from a world with a later clock) counts as long ago
                n.output = out;
                n.last = time;
                again = changed = true;
            }
        }
        for (int[] o : out) Arrays.fill(o, NONE);
        for (Wire w : wires) {
            if (w.to >= 0) continue;
            int v = wireValue(w, inputs), s = -w.to - 1;
            for (int c = 0; c < CH; c++) if (w.channel < 0 || w.channel == c) out[s][c] = Math.max(out[s][c], v);
        }
        return false;
    }

    /** True when the last {@link #tick} changed a node's output or memory (the terminal outputs are compared by the caller). */
    public boolean changed;

    private int[] nodeInputs(Node n, Wire[] feed, int[][] inputs) {
        int[] in = new int[n.op.inputs()];
        for (int p = 0; p < in.length; p++) in[p] = feed == null || feed[p] == null ? NONE : wireValue(feed[p], inputs);
        n.op.fill(in, n.settings);
        return in;
    }

    /** The port values node {@code i} reads (gates only); NONE ports are replaced by their settings. */
    public int[] nodeInputs(int i, int[][] inputs) {
        Node n = nodes.get(i);
        int[] in = new int[n.op.inputs()];
        Arrays.fill(in, NONE);
        for (Wire w : wires) if (w.to == i) in[w.port] = wireValue(w, inputs);
        n.op.fill(in, n.settings);
        return in;
    }

    public int wireValue(Wire w, int[][] inputs) {
        if (w.from >= 0) return nodes.get(w.from).output;
        int[] in = inputs[-w.from - 1];
        return w.channel < 0 ? SignalNetwork.max(in) : in[w.channel];
    }

    // ---- editing ----

    /** Adds a gate, or an emitter when {@code op} is null. Returns its index, or -1 when full. */
    public int addNode(GateOp op, int x, int y) {
        if (nodes.size() >= MAX_NODES || op != null && !op.inCircuit()) return -1;
        Node n = new Node();
        n.id = nextId++;
        n.op = op;
        n.emitter = op == null;
        if (op != null) n.settings = op.defaults();
        n.x = Math.max(-LIMIT, Math.min(LIMIT, x));
        n.y = Math.max(-LIMIT, Math.min(LIMIT, y));
        nodes.add(n);
        return nodes.size() - 1;
    }

    public void moveNode(int i, int x, int y) {
        if (i < 0 || i >= nodes.size()) return;
        nodes.get(i).x = Math.max(-LIMIT, Math.min(LIMIT, x));
        nodes.get(i).y = Math.max(-LIMIT, Math.min(LIMIT, y));
    }

    /** Removes a node and its wires; later nodes shift down and wires follow. */
    public void removeNode(int i) {
        if (i < 0 || i >= nodes.size()) return;
        nodes.remove(i);
        List<Wire> kept = new ArrayList<>();
        for (Wire w : wires) {
            if (w.from == i || w.to == i) continue;
            kept.add(new Wire(w.from > i ? w.from - 1 : w.from, w.to > i ? w.to - 1 : w.to, w.port, w.channel));
        }
        wires = kept;
    }

    /** Wires a source to a sink, replacing the wire already in a node input port. Returns false if it is not allowed. */
    public boolean connect(int from, int to, int port, int channel) {
        Wire w = normalize(new Wire(from, to, port, channel));
        if (!valid(w) || (wires.stream().noneMatch(o -> samePair(o, w)) && wires.size() >= MAX_WIRES)) return false;
        wires.removeIf(o -> samePair(o, w) || (w.to >= 0 && o.to == w.to && o.port == w.port));
        wires.add(w);
        return true;
    }

    /** Removes the wires at one pin: a source ({@code id} node or terminal) or a sink (node input {@code port}, or terminal). */
    public void clearPin(boolean source, int id, int port) {
        wires.removeIf(w -> source ? w.from == id : w.to == id && (id < 0 || w.port == port));
    }

    public void setEmitter(int i, int value) {
        if (i >= 0 && i < nodes.size() && nodes.get(i).emitter) nodes.get(i).value = int16(value);
    }

    /** Sets what input {@code port} of gate {@code i} reads while it is unwired; ignored for a port without a setting. */
    public void setSetting(int i, int port, int value) {
        if (i < 0 || i >= nodes.size() || nodes.get(i).op == null || !nodes.get(i).op.hasSetting(port)) return;
        nodes.get(i).settings[port] = nodes.get(i).op.clampSetting(port, value);
    }

    public void setTimer(int i, int length, int period) {
        if (i < 0 || i >= nodes.size() || nodes.get(i).op != GateOp.TIMER) return;
        setSetting(i, 0, length);
        setSetting(i, 1, period);
    }

    /** Gives only {@code face} this sign; other faces may already carry it. */
    public void setSign(int face, int sign) {
        if (face < 0 || face >= SIGNS || sign < 0 || sign >= SIGNS) return;
        signs[face] = sign;
    }

    /** Moves each face's sign to a new face: the sign on face f ends up on face {@code to(f)} (Direction ordinals); {@code to} must be a permutation. */
    public void remapFaces(java.util.function.IntUnaryOperator to) {
        int[] old = signs.clone();
        for (int f = 0; f < SIGNS; f++) signs[to.applyAsInt(f)] = old[f];
    }

    /** Sign-indexed input rows from face-indexed ones (null = all NONE): per channel the max over every face with that sign, fresh arrays. */
    public int[][] signInputs(int[][] byFace) {
        int[][] in = new int[SIGNS][CH];
        for (int[] r : in) Arrays.fill(r, NONE);
        for (int f = 0; f < SIGNS; f++) {
            if (byFace[f] == null) continue;
            for (int c = 0; c < CH; c++) in[signs[f]][c] = Math.max(in[signs[f]][c], byFace[f][c]);
        }
        return in;
    }

    // ---- validation ----

    /** Brings anything loaded from NBT or the network into range. Idempotent. */
    public void sanitize() {
        for (int i = 0; i < SIGNS; i++) if (signs[i] < 0 || signs[i] >= SIGNS) signs[i] = i;
        // cut first: removeNode per bad node is quadratic on a crafted payload
        if (nodes.size() > MAX_NODES) nodes.subList(MAX_NODES, nodes.size()).clear();
        if (wires.size() > MAX_WIRES) wires = new ArrayList<>(wires.subList(0, MAX_WIRES));
        for (int i = nodes.size() - 1; i >= 0; i--) {
            Node n = nodes.get(i);
            if (!n.emitter && n.op == null) removeNode(i);
        }
        // ids: keep valid unique ones, give the rest fresh ones above everything seen (a huge id counts as invalid)
        Set<Integer> ids = new HashSet<>();
        for (Node n : nodes) {
            if (n.id < 0 || n.id >= 1 << 24 || !ids.add(n.id)) n.id = -1;
            else nextId = Math.max(nextId, n.id + 1);
        }
        nextId = Math.max(0, Math.min(nextId, 1 << 24));
        for (Node n : nodes) if (n.id < 0) n.id = nextId++;
        for (Node n : nodes) {
            if (n.emitter) n.op = null;
            n.x = Math.max(-LIMIT, Math.min(LIMIT, n.x));
            n.y = Math.max(-LIMIT, Math.min(LIMIT, n.y));
            n.value = int16(n.value);
            int[] def = n.emitter ? new int[0] : n.op.defaults(), set = n.settings;
            for (int p = 0; p < def.length; p++) if (n.op.hasSetting(p) && set != null && p < set.length) def[p] = n.op.clampSetting(p, set[p]);
            n.settings = def;
            n.output = n.output == NONE ? NONE : int16(n.output);
            n.st.q = n.st.q == NONE ? NONE : int16(n.st.q); // NONE: a flip-flop that has stored nothing yet
            if (n.last < LONG_AGO) n.last = LONG_AGO; // an older stamp overflows the hold check in tick and freezes the node
        }
        Set<Long> ports = new HashSet<>();
        List<Wire> kept = new ArrayList<>();
        for (Wire raw : wires) {
            Wire w = normalize(raw);
            if (kept.size() >= MAX_WIRES || !valid(w) || kept.stream().anyMatch(o -> samePair(o, w))) continue;
            if (w.to >= 0 && !ports.add(w.to * 16L + w.port)) continue;
            kept.add(w);
        }
        wires = kept;
    }

    private static int int16(int v) {
        return Math.max(SignalNetwork.MIN_SIGNAL, Math.min(SignalNetwork.MAX_SIGNAL, v));
    }

    /** The channel only matters at a terminal end, and a terminal sink has no port. */
    private static Wire normalize(Wire w) {
        return new Wire(w.from, w.to, w.to < 0 ? 0 : w.port, w.from < 0 || w.to < 0 ? w.channel : -1);
    }

    private static boolean samePair(Wire a, Wire b) {
        return a.from == b.from && a.to == b.to && a.port == b.port;
    }

    private boolean valid(Wire w) {
        if (w.channel < -1 || w.channel >= CH || w.from < -SIGNS || w.from >= nodes.size() || w.to < -SIGNS || w.to >= nodes.size()) return false;
        if (w.to < 0) return true;
        Node sink = nodes.get(w.to);
        return !sink.emitter && sink.op != null && w.port >= 0 && w.port < sink.op.inputs();
    }
}
