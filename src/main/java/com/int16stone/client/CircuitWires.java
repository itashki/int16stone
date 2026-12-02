package com.int16stone.client;

import com.int16stone.Circuit;
import com.int16stone.GateOp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The wires of the circuit editor: where they run and how they are drawn. Pure (no Minecraft types), so it is
 * unit-tested and can be drawn outside the game.
 *
 * <p>Wires run along the lines of a lattice of {@link #G} pixels in design coordinates (the field's centre is 0,0
 * before panning). Nodes sit on that lattice ({@link #snap}), so every pin is a lattice point. A net is the wires of
 * one colour that leave one pin: they share a path and branch at dots. Nets are routed one after another, each along
 * the cheapest path that goes round the nodes, keeps off the lines other nets already run on and crosses them square.
 * The search is exact on purpose: one that leans on its guess of the way left is twice as fast, but now and then it
 * lays a long wire along another's line, which is the one thing a reader cannot untangle.
 */
public final class CircuitWires {
    /** Lattice pitch, node width, half the field's size and how far outside the field the terminal pins are, in pixels. */
    public static final int G = 4, NW = 36, FW = 120, FH = 60, TERM = 12;
    /** The colour of a wire that carries every channel: drawn as a ribbon of three strands. */
    public static final int MULTI = 0;
    private static final int CASING = 0xFF111111, HALO = 0xFF606060;
    private static final int[] STRANDS = {0xFFFF4040, 0xFFFFE040, 0xFF4080FF}; // red, yellow and blue strands, after the multi wire
    private static final int MARGIN = 24; // lattice rows routed above and below the field
    // costs in lattice steps: a bend, crossing another net, running along another net's line, bending where another net passes, a blocked point;
    // and the mild ones that spread wires out: a point next to a node, a line next to a wide wire's
    private static final int BEND = 3, CROSS = 4, SHARE = 60, TOUCH = 40, WALL = 60, HUG = 2, CROWD = 2;
    private static final int EDGE = 20; // a step along the unseen column beyond the terminals: for the wires that end there, not a way round for the others
    public interface Canvas {
        void fill(int x1, int y1, int x2, int y2, int argb);
    }

    // ---- geometry shared with the screen ----

    /** The lattice line nearest to a design coordinate. */
    public static int snap(int v) {
        return Math.floorDiv(v + G / 2, G) * G;
    }

    public static int nodeH(Circuit.Node n) {
        return n.emitter || n.op.inputs() < 2 ? 16 : n.op.inputs() == 2 ? 24 : 40;
    }

    /** Pin offsets below a node's top: a lone input is at the middle, two or three are 16 apart from near the top. */
    public static int inY(Circuit.Node n, int port) {
        return n.op.inputs() < 2 ? 8 : 4 + 16 * port;
    }

    public static int outY(Circuit.Node n) {
        return nodeH(n) / 2;
    }

    /** A terminal pin in design coordinates: the input terminals are left of the field, the output terminals right of it. */
    public static int termX(boolean source, int panX) {
        return (source ? -FW - TERM : FW + TERM) - snap(panX);
    }

    public static int termY(int sign, int panY) {
        return -FH + 8 + 20 * sign - snap(panY);
    }

    // ---- result ----

    /** Per wire of the design: its corners from the source pin to the sink pin, x and y in turn, in lattice units. */
    public final int[][] paths;
    /** Per wire: its net. Nets are numbered in drawing order. */
    public final int[] nets;
    private final int[] colors;
    private final List<int[]> dots = new ArrayList<>(); // {net, x, y}: where a net branches

    private CircuitWires(int n, int[] colors) {
        paths = new int[n][];
        nets = new int[n];
        this.colors = colors;
    }

    /**
     * Routes every wire of {@code design} as the editor shows it panned by {@code panX}, {@code panY}.
     * {@code colors[i]} is the colour of wire i (ARGB, or {@link #MULTI}).
     */
    public static CircuitWires route(Circuit design, int panX, int panY, int[] colors) {
        int n = design.wires.size();
        CircuitWires r = new CircuitWires(n, colors);
        // the lattice between the two terminal columns and one line beyond each, MARGIN rows above and below the field
        int left = termX(true, panX) / G, right = termX(false, panX) / G, top = (-FH - snap(panY)) / G;
        Grid grid = new Grid(left - 1, top - MARGIN, right - left + 3, 2 * FH / G + 1 + 2 * MARGIN, n);
        for (Circuit.Node node : design.nodes) {
            int x = snap(node.x) / G, y = snap(node.y) / G;
            // the value above the node and a timer's bar below it are part of what a wire must go round
            grid.block(x, y - 2, x + NW / G, y + nodeH(node) / G + (node.op == GateOp.TIMER ? 1 : 0));
            grid.stub(x + NW / G + 1, y + outY(node) / G);
            for (int p = 0; !node.emitter && p < node.op.inputs(); p++) grid.stub(x - 1, y + inY(node, p) / G);
        }
        // no wire runs along a terminal column, and none through a terminal's pin
        grid.rail(left);
        grid.rail(right);
        for (int s = 0; s < 6; s++) {
            grid.block(left, termY(s, panY) / G, left, termY(s, panY) / G);
            grid.block(right, termY(s, panY) / G, right, termY(s, panY) / G);
            grid.stub(left + 1, termY(s, panY) / G);
            grid.stub(right - 1, termY(s, panY) / G);
        }
        int[][] pins = new int[n][];
        Map<Long, List<Integer>> byNet = new LinkedHashMap<>(); // wires by source pin and colour
        for (int i = 0; i < n; i++) {
            Circuit.Wire w = design.wires.get(i);
            pins[i] = pins(design, w, panX, panY);
            byNet.computeIfAbsent((long) w.from() << 32 | colors[i] & 0xFFFFFFFFL, k -> new ArrayList<>()).add(i);
        }
        // nets between nodes first, so that panning (which moves the terminals past the nodes) leaves them alone; short nets before long ones
        List<List<Integer>> order = new ArrayList<>(byNet.values());
        order.sort(Comparator.<List<Integer>>comparingInt(l -> design.wires.get(l.get(0)).from() < 0 ? 1 : 0)
                .thenComparingInt(l -> l.stream().mapToInt(i -> span(pins[i])).sum()));
        // the wide wires are drawn first: a thin wire stays whole where it crosses one
        int net = 0, drawn = 0, wides = (int) order.stream().filter(l -> wide(colors[l.get(0)])).count();
        for (List<Integer> wires : order) {
            boolean wide = wide(colors[wires.get(0)]);
            int place = wide ? drawn++ : wides + net - drawn;
            net++;
            wires.sort(Comparator.comparingInt(i -> span(pins[i])));
            int[] first = pins[wires.get(0)];
            grid.start(net, wide, first[0], first[1]);
            for (int i : wires) {
                r.nets[i] = place;
                if (grid.outside(pins[i])) continue;
                int[] dot = grid.connect(pins[i][2], pins[i][3]);
                if (dot != null) r.dots.add(new int[] {place, dot[0], dot[1]});
            }
            for (int i : wires) r.paths[i] = grid.outside(pins[i]) ? new int[0] : grid.path(pins[i]);
        }
        return r;
    }

    /** A wire's ends in lattice units: source x, y, sink x, y. */
    private static int[] pins(Circuit design, Circuit.Wire w, int panX, int panY) {
        int[] p = new int[4];
        if (w.from() < 0) {
            p[0] = termX(true, panX) / G;
            p[1] = termY(-w.from() - 1, panY) / G;
        } else {
            Circuit.Node n = design.nodes.get(w.from());
            p[0] = (snap(n.x) + NW) / G;
            p[1] = (snap(n.y) + outY(n)) / G;
        }
        if (w.to() < 0) {
            p[2] = termX(false, panX) / G;
            p[3] = termY(-w.to() - 1, panY) / G;
        } else {
            Circuit.Node n = design.nodes.get(w.to());
            p[2] = snap(n.x) / G;
            p[3] = (snap(n.y) + inY(n, w.port())) / G;
        }
        return p;
    }

    /** A wire too dark to see on the field's ground; it is drawn on a grey halo. */
    private static boolean dark(int color) {
        return color != MULTI && (color >> 16 & 255) + (color >> 8 & 255) + (color & 255) < 96;
    }

    /** Three pixels wide: a ribbon, or a dark wire with its halo. */
    private static boolean wide(int color) {
        return color == MULTI || dark(color);
    }

    private static int span(int[] p) {
        return Math.abs(p[2] - p[0]) + Math.abs(p[3] - p[1]);
    }

    /**
     * The lattice the nets are routed on: what blocks each point and which net runs along each line. A point is
     * numbered {@code (row + 1) << sh | column}, with an unused row above and below and unused columns to the right,
     * so a neighbour's number is always inside the arrays.
     */
    private static final class Grid {
        final int x0, y0, w, h, sh, mask;
        final int[] wall;        // per point: how many boxes cover it
        final boolean[] near;    // per point: a box covers it or a point next to it
        final boolean[] rail;    // per point: wires only cross it, heading east or west
        final boolean[] stub;    // per point: it is the one in front of a pin, where that pin's wires part, and no place for another's
        final boolean[] wide;    // per net (they count from 1): it is three pixels wide
        final int[] east, south; // per point: the net on the line to its east / south neighbour, 0 = free
        final int[] mark, parent; // the net being routed: its points and, per point, the one before it on the way from the source
        final int[] cost, came, seen; // per state (point * 4 + heading) of one search
        final int[] step;        // per heading (east, south, west, north): what it adds to a point's number
        final List<Integer> tree = new ArrayList<>();
        long[] heap = new long[1024];
        int heapSize, search, net, src, dst, gate, edge;
        boolean srcFree, dstFree;

        Grid(int x0, int y0, int w, int h, int nets) {
            this.x0 = x0;
            this.y0 = y0;
            this.w = w;
            this.h = h;
            sh = 32 - Integer.numberOfLeadingZeros(w);
            mask = (1 << sh) - 1;
            step = new int[] {1, 1 << sh, -1, -(1 << sh)};
            int size = h + 2 << sh;
            wide = new boolean[nets + 1];
            wall = new int[size];
            near = new boolean[size];
            rail = new boolean[size];
            stub = new boolean[size];
            east = new int[size];
            south = new int[size];
            mark = new int[size];
            parent = new int[size];
            cost = new int[size * 4];
            came = new int[size * 4];
            seen = new int[size * 4];
        }

        /** Blocks a box of points. The outermost lines stay open: they are out of sight, and the wires to nodes outside the view end there. */
        void block(int x1, int y1, int x2, int y2) {
            for (int y = Math.max(y1 - 1, y0 + 1); y <= Math.min(y2 + 1, y0 + h - 2); y++)
                for (int x = Math.max(x1 - 1, x0 + 1); x <= Math.min(x2 + 1, x0 + w - 2); x++) {
                    near[point(x, y)] = true;
                    if (x >= x1 && x <= x2 && y >= y1 && y <= y2) wall[point(x, y)]++;
                }
        }

        /** Keeps the point in front of a pin for that pin's wires. */
        void stub(int x, int y) {
            if (inside(x, y)) stub[point(x, y)] = true;
        }

        /** Makes column {@code x} one that wires only cross. */
        void rail(int x) {
            for (int y = y0; y < y0 + h; y++) {
                rail[point(x, y)] = true;
                for (int i = -1; i <= 1; i++) near[point(x + i, y)] = true;
            }
        }

        /** The point of a pin; one outside the lattice is moved to its edge. */
        int point(int x, int y) {
            return Math.max(0, Math.min(h - 1, y - y0)) + 1 << sh | Math.max(0, Math.min(w - 1, x - x0));
        }

        int x(int p) {
            return (p & mask) + x0;
        }

        int y(int p) {
            return (p >> sh) - 1 + y0;
        }

        /** In one of the two unseen columns beyond the terminals. */
        boolean onEdge(int p) {
            return (p & mask) == 0 || (p & mask) == w - 1;
        }

        boolean inside(int x, int y) {
            return x >= x0 && x < x0 + w && y >= y0 && y < y0 + h;
        }

        /** Both ends of a wire lie off the same side of the lattice: nothing of it is in view. */
        boolean outside(int[] pins) {
            return pins[0] < x0 && pins[2] < x0 || pins[0] >= x0 + w && pins[2] >= x0 + w || pins[1] < y0 && pins[3] < y0 || pins[1] >= y0 + h && pins[3] >= y0 + h;
        }

        void start(int net, boolean wide, int x, int y) {
            this.net = net;
            this.wide[net] = wide;
            src = point(x, y);
            srcFree = !inside(x, y) || x == x0 + w - 1; // a pin moved to the edge may be left in any direction
            tree.clear();
            tree.add(src);
            mark[src] = net;
            parent[src] = -1;
        }

        /** The net on the line that leaves point {@code p} with heading {@code d}; 0 when free. */
        int line(int p, int d) {
            return d == 0 ? east[p] : d == 1 ? south[p] : d == 2 ? east[p - 1] : south[p - (1 << sh)];
        }

        boolean foreign(int p, int d) {
            int l = line(p, d);
            return l != 0 && l != net;
        }

        /** A line beside the one from {@code p} with heading {@code d} is another net's, and one of the two is wide. */
        boolean crowded(int p, int d) {
            int side = step[d + 1 & 3], a = line(p + side, d), b = line(p - side, d);
            return a != 0 && a != net && (wide[a] || wide[net]) || b != 0 && b != net && (wide[b] || wide[net]);
        }

        /**
         * Joins a sink pin to the net: the cheapest path from the source pin (the first sink) or from anywhere on the
         * net's wires (later sinks). Returns the point a later sink branches off at, null for the first or at the pin.
         */
        int[] connect(int x, int y) {
            dst = point(x, y);
            dstFree = !inside(x, y) || x == x0;
            boolean first = tree.size() == 1;
            if (mark[dst] == net) return null; // two pins on one point
            gate = dstFree ? 0 : WALL * wall[dst - 1]; // a blocked way into the pin costs every path the same
            edge = onEdge(src) || onEdge(dst) ? 0 : EDGE; // a wire that ends beyond the terminals may run there
            int end = search(first);
            if (end < 0) return null; // cannot happen on a connected lattice; path() then draws a plain elbow
            List<Integer> path = new ArrayList<>();
            for (int s = end; s >= 0; s = came[s]) path.add(s >> 2);
            int at = path.get(path.size() - 1);
            for (int i = path.size() - 2; i >= 0; i--) {
                int p = path.get(i), a = Math.min(p, at), row = (a >> sh) - 1, col = a & mask;
                // the outermost lines are out of sight: wires to nodes outside the view may pile up there
                if (Math.abs(p - at) == 1 && east[a] == 0 && row > 0 && row < h - 1) east[a] = net;
                if (Math.abs(p - at) != 1 && south[a] == 0 && col > 0 && col < w - 1) south[a] = net;
                if (mark[p] != net) {
                    parent[p] = at;
                    mark[p] = net;
                    tree.add(p);
                }
                at = p;
            }
            int from = path.get(path.size() - 1);
            return first || from == src ? null : new int[] {x(from), y(from)};
        }

        /** The search for {@link #dst} from the net's points; returns the state it ends in, -1 when there is no way. */
        private int search(boolean first) {
            search++;
            heapSize = 0;
            for (int p : tree)
                for (int d = 0; d < 4; d++)
                    if (!first || srcFree || d == 0) open(p * 4 + d, 0, -1);
            while (heapSize > 0) {
                int s = (int) (pop() & 0xFFFFF), p = s >> 2, d = s & 3;
                if (seen[s] == -search) continue;
                seen[s] = -search; // closed
                if (p == dst && (dstFree || d == 0)) return s;
                boolean others = foreign(p, 0) || foreign(p, 1) || foreign(p, 2) || foreign(p, 3);
                for (int d2 = 0; d2 < 4; d2++) {
                    int q = p + step[d2], qx = q & mask, qy = (q >> sh) - 1;
                    if (d2 == (d ^ 2) || qx >= w || qy < 0 || qy >= h) continue; // a step west of column 0 lands in the unused columns
                    if (d2 % 2 == 1 ? rail[q] : rail[p] && d2 != d) continue;
                    int c = cost[s] + 1;
                    // every net of a pin runs on the one line out of it or into it, so that line is free to share, and so is the turn at its far end
                    boolean pinLine = q == dst || p == src, pinTurn = pinLine || came[s] >= 0 && came[s] >> 2 == src;
                    if (d2 != d) c += BEND + (others && !pinTurn ? TOUCH : 0);
                    else if (foreign(p, d + 1 & 3) || foreign(p, d + 3 & 3)) c += CROSS;
                    if (foreign(p, d2)) c += pinLine ? 0 : SHARE;
                    else if (crowded(p, d2)) c += CROWD;
                    if (q != dst) c += WALL * wall[q] + (near[q] ? HUG : 0) + (d2 % 2 == 1 && onEdge(q) ? edge : 0) + (stub[q] && q != dst - 1 && q != src + 1 ? WALL : 0);
                    open(q * 4 + d2, c, s);
                }
            }
            return -1;
        }

        private void open(int s, int c, int from) {
            if (seen[s] == -search || seen[s] == search && cost[s] <= c) return;
            seen[s] = search;
            cost[s] = c;
            came[s] = from;
            int p = s >> 2, dx = (dst & mask) - (p & mask), dy = (dst >> sh) - (p >> sh), far = Math.abs(dx) + Math.abs(dy) + BEND * bends(dx, dy, s & 3) + (dx > 1 || dx < 0 || dy != 0 ? gate : 0);
            // cheapest first; of equals the one nearest the pin, so a search runs at it instead of flooding
            long key = (long) (c + far) << 40 | (long) far << 20 | s;
            if (heapSize == heap.length) heap = Arrays.copyOf(heap, heapSize * 2);
            int i = heapSize++;
            for (; i > 0 && heap[(i - 1) / 2] > key; i = (i - 1) / 2) heap[i] = heap[(i - 1) / 2];
            heap[i] = key;
        }

        /** At least this many bends lie between a state and a pin entered heading east: the search wastes no time on paths that cannot be cheap. */
        private int bends(int dx, int dy, int d) {
            if (dstFree) return dx != 0 && dy != 0 ? 1 : 0;
            if (dy == 0) return dx > 0 && d == 0 ? 0 : dx > 0 && d != 2 ? 1 : 2;
            if (d % 2 == 0) return 2;
            return (d == 1) == (dy > 0) ? 1 : 3;
        }

        private long pop() {
            long top = heap[0], last = heap[--heapSize];
            int i = 0;
            for (int k; (k = 2 * i + 1) < heapSize; i = k) {
                if (k + 1 < heapSize && heap[k + 1] < heap[k]) k++;
                if (heap[k] >= last) break;
                heap[i] = heap[k];
            }
            heap[i] = last;
            return top;
        }

        /** The corners of the routed wire with these pins, from the source to the sink (a pin off the lattice ends at its edge). */
        int[] path(int[] pins) {
            int end = point(pins[2], pins[3]);
            if (mark[end] != net) return new int[] {pins[0], pins[1], pins[2], pins[1], pins[2], pins[3]};
            List<Integer> pts = new ArrayList<>();
            for (int p = end; p >= 0; p = parent[p]) pts.add(p);
            int[] xy = new int[pts.size() * 2];
            for (int i = pts.size() - 1, k = 0; i >= 0; i--) {
                xy[k++] = x(pts.get(i));
                xy[k++] = y(pts.get(i));
            }
            return corners(xy);
        }
    }

    /** Drops repeated points and the points inside a straight run. */
    static int[] corners(int[] xy) {
        int[] out = new int[xy.length];
        int k = 0;
        for (int i = 0; i < xy.length; i += 2) {
            if (k >= 2 && out[k - 2] == xy[i] && out[k - 1] == xy[i + 1]) continue;
            if (k >= 4 && (out[k - 4] == out[k - 2] && out[k - 2] == xy[i] && between(out[k - 3], out[k - 1], xy[i + 1])
                    || out[k - 3] == out[k - 1] && out[k - 1] == xy[i + 1] && between(out[k - 4], out[k - 2], xy[i]))) k -= 2;
            out[k++] = xy[i];
            out[k++] = xy[i + 1];
        }
        return Arrays.copyOf(out, k);
    }

    private static boolean between(int a, int b, int c) {
        return a <= b && b <= c || a >= b && b >= c;
    }

    // ---- drawing ----

    /**
     * Draws the wires with the design's origin at pixel {@code ox}, {@code oy}. Wires cross plainly and branch at a
     * dot. The wide wires lie under the thin ones, and a ribbon's dark casing cuts the ribbons it crosses.
     * With {@code hot} given, the wires it marks are drawn last and the others dimmed.
     */
    public void draw(Canvas c, int ox, int oy, boolean[] hot) {
        int count = Arrays.stream(nets).max().orElse(-1) + 1;
        for (int pass = 0; pass < (hot == null ? 1 : 2); pass++)
            for (int net = 0; net < count; net++) {
                boolean lit = pass == 1, dim = hot != null && !lit;
                for (int layer = 0; layer < 2; layer++)
                    for (int i = 0; i < paths.length; i++)
                        if (nets[i] == net && (hot != null && hot[i]) == lit) stroke(c, pixels(paths[i], ox, oy), colors[i], layer == 0, dim);
                for (int[] dot : dots) {
                    if (dot[0] != net) continue;
                    int color = MULTI; // a ribbon is wide enough to show its branch without a dot
                    for (int i = 0; i < paths.length; i++)
                        if (nets[i] == net && (hot != null && hot[i]) == lit && on(paths[i], dot[1], dot[2])) color = colors[i];
                    if (color == MULTI) continue;
                    int x = ox + dot[1] * G, y = oy + dot[2] * G;
                    c.fill(x - 1, y - 1, x + 2, y + 2, dim ? dim(color) : color);
                }
            }
    }

    private static int[] pixels(int[] path, int ox, int oy) {
        int[] p = new int[path.length];
        for (int i = 0; i < p.length; i += 2) {
            p[i] = ox + path[i] * G;
            p[i + 1] = oy + path[i + 1] * G;
        }
        return p;
    }

    private static boolean on(int[] path, int x, int y) {
        for (int i = 0; i + 3 < path.length; i += 2)
            if (between(path[i], x, path[i + 2]) && between(path[i + 1], y, path[i + 3])) return true;
        return false;
    }

    private static int dim(int argb) {
        return 0xFF000000 | (argb >> 16 & 255) * 2 / 5 << 16 | (argb >> 8 & 255) * 2 / 5 << 8 | (argb & 255) * 2 / 5;
    }

    /** The wires of the topmost net that pass within a pixel of {@code px}, {@code py} (marked per wire), or null. */
    public boolean[] at(int px, int py, int ox, int oy) {
        int net = -1;
        for (int i = 0; i < paths.length; i++) if (nets[i] > net && near(pixels(paths[i], ox, oy), px, py)) net = nets[i];
        if (net < 0) return null;
        boolean[] hit = new boolean[paths.length];
        for (int i = 0; i < paths.length; i++) hit[i] = nets[i] == net && near(pixels(paths[i], ox, oy), px, py);
        return hit;
    }

    private static boolean near(int[] p, int x, int y) {
        for (int i = 0; i + 3 < p.length; i += 2)
            if (x >= Math.min(p[i], p[i + 2]) - 1 && x <= Math.max(p[i], p[i + 2]) + 1 && y >= Math.min(p[i + 1], p[i + 3]) - 1 && y <= Math.max(p[i + 1], p[i + 3]) + 1) return true;
        return false;
    }

    /** A square of the ribbon's strands: the swatch of "every channel". */
    public static void swatch(Canvas c, int x, int y, int size) {
        for (int k = 0; k < 3; k++) c.fill(x, y + size * k / 3, x + size, y + size * (k + 1) / 3, STRANDS[k]);
    }

    /** The corners of a wire still being dragged: out of the pin, across at the middle, in pixels. */
    public static int[] elbow(int x1, int y1, int x2, int y2) {
        int xm = (x1 + x2) / 2;
        return corners(new int[] {x1, y1, xm, y1, xm, y2, x2, y2});
    }

    /**
     * Draws one layer of a wire along the corners {@code p} (pixels): what lies under it, or the wire itself. Under a
     * ribbon lies a dark casing that cuts the ribbons it crosses; under a wire too dark to see lies a grey halo.
     */
    public static void stroke(Canvas c, int[] p, int color, boolean under, boolean dim) {
        boolean dark = dark(color);
        if (under && color != MULTI && !dark) return;
        int r = (color == MULTI ? 1 : 0) + (under ? 1 : 0);
        if (under || color != MULTI) {
            int argb = !under ? dim && !dark ? dim(color) : color : dark ? dim ? dim(HALO) : HALO : CASING;
            for (int i = 0; i + 3 < p.length; i += 2)
                c.fill(Math.min(p[i], p[i + 2]) - r, Math.min(p[i + 1], p[i + 3]) - r, Math.max(p[i], p[i + 2]) + r + 1, Math.max(p[i + 1], p[i + 3]) + r + 1, argb);
            return;
        }
        // the ribbon: three strands side by side, each keeping its side round every corner
        int n = p.length / 2;
        for (int k = -1; k <= 1; k++) {
            int argb = dim ? dim(STRANDS[k + 1]) : STRANDS[k + 1];
            int px = 0, py = 0;
            for (int i = 0; i < n; i++) {
                // the strand's corner: moved k pixels to the left of the run before it and of the run after it
                int x = p[2 * i], y = p[2 * i + 1];
                for (int e = i - 1; e <= i; e++) {
                    if (e < 0 || e >= n - 1) continue;
                    x += k * Integer.signum(p[2 * e + 3] - p[2 * e + 1]);
                    y -= k * Integer.signum(p[2 * e + 2] - p[2 * e]);
                }
                if (i > 0) c.fill(Math.min(px, x), Math.min(py, y), Math.max(px, x) + 1, Math.max(py, y) + 1, argb);
                px = x;
                py = y;
            }
        }
    }
}
