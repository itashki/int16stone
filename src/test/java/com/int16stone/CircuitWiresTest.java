package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.int16stone.client.CircuitWires;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CircuitWiresTest {
    private static final int G = CircuitWires.G, WHITE = 0xFFFFFFFF;

    /** The editor's colours: a wire with a terminal end has its channel's colour (any colour will do here) or is a ribbon. */
    private static int[] colors(Circuit c) {
        int[] colors = new int[c.wires.size()];
        for (int i = 0; i < colors.length; i++) {
            Circuit.Wire w = c.wires.get(i);
            colors[i] = w.from() >= 0 && w.to() >= 0 ? WHITE : w.channel() < 0 ? CircuitWires.MULTI : 0xFF000000 | 0x101010 * (w.channel() + 1);
        }
        return colors;
    }

    private static CircuitWires route(Circuit c) {
        return CircuitWires.route(c, 0, 0, colors(c));
    }

    /** Every lattice point a path passes, x and y packed. */
    private static List<Long> points(int[] path) {
        List<Long> l = new ArrayList<>();
        for (int i = 0; i + 3 < path.length; i += 2) {
            int dx = Integer.signum(path[i + 2] - path[i]), dy = Integer.signum(path[i + 3] - path[i + 1]);
            assertTrue(dx == 0 || dy == 0, "a wire runs along the lattice");
            for (int x = path[i], y = path[i + 1]; x != path[i + 2] || y != path[i + 3]; x += dx, y += dy) l.add((long) x << 32 | y & 0xFFFFFFFFL);
        }
        if (path.length >= 2) l.add((long) path[path.length - 2] << 32 | path[path.length - 1] & 0xFFFFFFFFL);
        return l;
    }

    /** The lattice lines a path runs along, as pairs of points, lower point first. */
    private static Set<String> lines(int[] path) {
        Set<String> s = new HashSet<>();
        List<Long> p = points(path);
        for (int i = 0; i + 1 < p.size(); i++) s.add(Math.min(p.get(i), p.get(i + 1)) + ">" + Math.max(p.get(i), p.get(i + 1)));
        return s;
    }

    /** What a wire must go round: a node with the value above it. */
    private static boolean covers(Circuit.Node n, long point) {
        int x = (int) (point >> 32) * G, y = (int) point * G;
        return x >= n.x && x <= n.x + CircuitWires.NW && y >= n.y - 8 && y <= n.y + CircuitWires.nodeH(n);
    }

    private static void assertEnds(Circuit c, CircuitWires r, int wire) {
        Circuit.Wire w = c.wires.get(wire);
        Circuit.Node from = c.nodes.get(w.from()), to = c.nodes.get(w.to());
        int[] p = r.paths[wire];
        assertTrue(p.length >= 4, "wire " + wire + " has a path");
        assertEquals((from.x + CircuitWires.NW) / G, p[0]);
        assertEquals((from.y + CircuitWires.outY(from)) / G, p[1]);
        assertEquals(to.x / G, p[p.length - 2]);
        assertEquals((to.y + CircuitWires.inY(to, w.port())) / G, p[p.length - 1]);
    }

    @Test
    void aWireGoesRoundTheNodeInItsWay() {
        Circuit c = new Circuit();
        c.addNode(GateOp.NOT, -100, 0);
        c.addNode(GateOp.ADD, -32, -8); // right between the two
        c.addNode(GateOp.NOT, 40, 0);
        assertTrue(c.connect(0, 2, 0, -1));
        CircuitWires r = route(c);
        assertEnds(c, r, 0);
        for (long p : points(r.paths[0])) assertFalse(covers(c.nodes.get(1), p), "the wire runs through the node");
        assertTrue(r.paths[0].length > 4, "a straight wire would cut through the node");
    }

    @Test
    void netsKeepOffEachOthersLines() {
        // two wires that would bend at the same place half way: each gets a line of its own
        Circuit c = new Circuit();
        c.addNode(GateOp.NOT, -100, -40);
        c.addNode(GateOp.NOT, -100, 20);
        c.addNode(GateOp.NOT, 40, 20);
        c.addNode(GateOp.NOT, 40, -40);
        assertTrue(c.connect(0, 2, 0, -1));
        assertTrue(c.connect(1, 3, 0, -1));
        CircuitWires r = route(c);
        assertEnds(c, r, 0);
        assertEnds(c, r, 1);
        Set<String> shared = lines(r.paths[0]);
        shared.retainAll(lines(r.paths[1]));
        assertTrue(shared.isEmpty(), "the two wires share " + shared);
    }

    @Test
    void aNetSharesItsWayAndBranchesAtADot() {
        Circuit c = new Circuit();
        c.addNode(GateOp.NOT, -100, 0);
        c.addNode(GateOp.NOT, 40, -40);
        c.addNode(GateOp.NOT, 40, 40);
        assertTrue(c.connect(0, 1, 0, -1));
        assertTrue(c.connect(0, 2, 0, -1));
        CircuitWires r = route(c);
        assertEquals(r.nets[0], r.nets[1]);
        Set<String> shared = lines(r.paths[0]);
        shared.retainAll(lines(r.paths[1]));
        assertFalse(shared.isEmpty(), "the wires of one output leave it together");
        List<int[]> dots = new ArrayList<>();
        r.draw((x1, y1, x2, y2, argb) -> {
            if (x2 - x1 == 3 && y2 - y1 == 3) dots.add(new int[] {x1 + 1, y1 + 1});
        }, 0, 0, null);
        assertEquals(1, dots.size(), "one branch, one dot");
        long at = (long) (dots.get(0)[0] / G) << 32 | dots.get(0)[1] / G & 0xFFFFFFFFL;
        assertTrue(points(r.paths[0]).contains(at) && points(r.paths[1]).contains(at), "the dot is where the two part");
    }

    @Test
    void wiresOfOtherColoursAtOnePinAreNetsOfTheirOwn() {
        Circuit c = new Circuit();
        c.addNode(GateOp.NOT, -40, 0);
        assertTrue(c.connect(-1, 0, 0, -1)); // the ribbon
        assertTrue(c.connect(0, -1, 0, 3));
        assertTrue(c.connect(0, -2, 0, 3)); // same pin, same colour: one net
        assertTrue(c.connect(0, -3, 0, 5));
        CircuitWires r = route(c);
        assertEquals(r.nets[1], r.nets[2]);
        assertTrue(r.nets[1] != r.nets[3]);
        assertEquals(0, r.nets[0], "a ribbon is drawn first, under the thin wires");
    }

    /** The lines two different nets both run along, leaving out the one line at each wire's own pins. */
    private static Set<String> sharedLines(CircuitWires r) {
        java.util.Map<String, Integer> owner = new java.util.HashMap<>();
        Set<String> shared = new HashSet<>();
        for (int i = 0; i < r.paths.length; i++) {
            List<Long> p = points(r.paths[i]);
            for (int k = 1; k + 2 < p.size(); k++) {
                String line = Math.min(p.get(k), p.get(k + 1)) + ">" + Math.max(p.get(k), p.get(k + 1));
                Integer other = owner.putIfAbsent(line, r.nets[i]);
                if (other != null && other != r.nets[i]) shared.add(line);
            }
        }
        return shared;
    }

    @Test
    void threeInputsEachGetAPinOnTheLattice() {
        Circuit c = new Circuit();
        Circuit.Node n = c.nodes.get(c.addNode(GateOp.TIMER, 0, 0));
        for (int p = 0; p < 3; p++) {
            assertEquals(0, CircuitWires.inY(n, p) % G);
            assertTrue(CircuitWires.inY(n, p) > 0 && CircuitWires.inY(n, p) < CircuitWires.nodeH(n));
        }
        assertEquals(0, CircuitWires.outY(n) % G);
    }

    /** A dozen gates in four columns with feedback, every kind of wire and several wires at one pin. */
    private static Circuit busy() {
        Circuit c = new Circuit();
        int[][] at = {{-104, -48}, {-104, -8}, {-44, -40}, {-44, 4}, {16, -48}, {16, -12}, {-104, 32}, {16, 28}, {-44, -76}, {76, -40}, {76, 8}, {-44, 44}};
        GateOp[] ops = {GateOp.ADD, GateOp.SUBTRACT, GateOp.MULTIPLY, GateOp.AND, GateOp.NOT, GateOp.SR_LATCH, GateOp.TIMER, GateOp.D_FLIP_FLOP, null, GateOp.GREATER, GateOp.XOR, GateOp.RANDOM};
        for (int i = 0; i < at.length; i++) c.addNode(ops[i], at[i][0], at[i][1]);
        int[][] wires = {{-1, 0, 0, -1}, {-2, 0, 1, 14}, {-3, 1, 0, -1}, {-4, 1, 1, 11}, {0, 2, 0, -1}, {1, 2, 1, -1}, {1, 3, 0, -1}, {6, 3, 1, -1}, {2, 4, 0, -1},
            {2, 5, 0, -1}, {3, 5, 1, -1}, {3, 7, 0, -1}, {6, 7, 1, -1}, {4, 9, 0, -1}, {5, 9, 1, -1}, {5, 10, 0, -1}, {7, 10, 1, -1}, {10, 6, 0, -1}, {9, 6, 1, -1},
            {9, -1, 0, -1}, {10, -2, 0, 3}, {5, -3, 0, -1}, {8, -4, 0, 5}, {4, -5, 0, -1}, {-6, -6, 0, -1}, {7, -6, 0, 1}, {11, -5, 0, 4}};
        for (int[] w : wires) assertTrue(c.connect(w[0], w[1], w[2], w[3]));
        return c;
    }

    @Test
    void noTwoNetsShareALineInABusyDesign() {
        Circuit c = busy();
        assertEquals(Set.of(), sharedLines(route(c)));
        // nor after a gate is moved to another free place, or the view is panned
        c.moveNode(5, 16, 60);
        assertEquals(Set.of(), sharedLines(route(c)));
        assertEquals(Set.of(), sharedLines(CircuitWires.route(c, 40, -20, colors(c))));
        // here a ribbon on its way to a terminal passes an output with two nets: it must leave the point in front of that pin free, or the second has no way out
        c.moveNode(5, 16, -12);
        c.moveNode(10, 60, 8);
        assertEquals(Set.of(), sharedLines(route(c)));
    }

    @Test
    void wiresAtOnePinPartRightInFrontOfIt() {
        // an output with a wire to a gate, a ribbon and a coloured wire, and another net passing close by
        Circuit c = new Circuit();
        c.addNode(GateOp.NOT, -20, 0);
        c.addNode(GateOp.NOT, 60, -40);
        c.addNode(GateOp.NOT, -20, 40);
        assertTrue(c.connect(0, 1, 0, -1));
        assertTrue(c.connect(0, -3, 0, -1));
        assertTrue(c.connect(0, -4, 0, 9));
        assertTrue(c.connect(2, -1, 0, 4)); // from below to the top terminal, past the first gate's output
        CircuitWires r = route(c);
        assertEquals(Set.of(), sharedLines(r));
        long front = (long) ((-20 + CircuitWires.NW) / G + 1) << 32 | CircuitWires.outY(c.nodes.get(0)) / G & 0xFFFFFFFFL;
        assertFalse(points(r.paths[3]).contains(front), "the point in front of a pin is kept for that pin's wires");
    }

    @Test
    void aWireBetweenGatesInViewStaysBetweenTheTerminals() {
        Circuit c = busy();
        c.moveNode(10, 68, 8); // the feedback wires have a long way round here; the unseen column beyond the output terminals is not part of it
        CircuitWires r = route(c);
        for (int i = 0; i < c.wires.size(); i++) {
            Circuit.Wire w = c.wires.get(i);
            if (w.from() < 0 || w.to() < 0) continue;
            for (long p : points(r.paths[i]))
                assertTrue((int) (p >> 32) > CircuitWires.termX(true, 0) / G && (int) (p >> 32) < CircuitWires.termX(false, 0) / G, "wire " + i + " leaves past the terminals");
        }
    }

    @Test
    void everyWireHasAPathHoweverTheNodesLie() {
        Circuit c = new Circuit();
        c.addNode(GateOp.ADD, 0, 0);
        c.addNode(GateOp.ADD, 0, 0); // on top of the first
        c.addNode(GateOp.ADD, -36, 4); // its output inside both
        c.addNode(GateOp.ADD, 36, -4); // touching them on the right
        for (int from = 0; from < 4; from++)
            for (int to = 0; to < 4; to++) assertTrue(c.connect(from, to, from % 2, -1));
        CircuitWires r = route(c);
        for (int i = 0; i < c.wires.size(); i++) assertEnds(c, r, i);
    }

    @Test
    void aWireOutOfViewIsLeftOut() {
        Circuit c = new Circuit();
        c.addNode(GateOp.NOT, -900, 0);
        c.addNode(GateOp.NOT, -800, 0);
        c.addNode(GateOp.NOT, 0, 0);
        assertTrue(c.connect(0, 1, 0, -1)); // both ends off the left
        assertTrue(c.connect(1, 2, 0, -1)); // comes in from the left
        CircuitWires r = route(c);
        assertEquals(0, r.paths[0].length);
        int[] p = r.paths[1];
        assertTrue(p.length >= 4);
        assertEquals(CircuitWires.termX(true, 0) / G - 1, p[0], "it starts on the line beyond the terminals");
        assertEquals(0, p[p.length - 2]);
        assertEquals(CircuitWires.inY(c.nodes.get(2), 0) / G, p[p.length - 1]);
    }

    @Test
    void panningMovesOnlyTheTerminalsWires() {
        Circuit c = new Circuit();
        c.addNode(GateOp.ADD, -60, -20);
        c.addNode(GateOp.ADD, -60, 20);
        c.addNode(GateOp.AND, 20, 0);
        c.addNode(GateOp.NOT, -20, -12);
        assertTrue(c.connect(0, 2, 0, -1));
        assertTrue(c.connect(1, 2, 1, -1));
        assertTrue(c.connect(2, 3, 0, -1)); // backwards
        assertTrue(c.connect(-1, 0, 0, -1));
        assertTrue(c.connect(2, -2, 0, 4));
        CircuitWires here = route(c), there = CircuitWires.route(c, 12, -8, colors(c));
        for (int i = 0; i < 3; i++) assertArrayEquals(here.paths[i], there.paths[i], "wire " + i);
        assertFalse(java.util.Arrays.equals(here.paths[3], there.paths[3]), "the terminal moved against the nodes");
        assertArrayEquals(here.paths, route(c).paths, "the same design routes the same way");
    }

    @Test
    void aFullDesignRoutes() {
        Random random = new Random(7);
        Circuit c = new Circuit();
        for (int i = 0; i < Circuit.MAX_NODES; i++) c.addNode(GateOp.values()[i % 8], -104 + i / 8 * 64, -48 + i % 8 * 44);
        for (int i = 0; i < Circuit.MAX_NODES; i++)
            for (int port = 0; port < 2; port++) assertTrue(c.connect(i < 8 ? -1 - random.nextInt(6) : random.nextInt(Circuit.MAX_NODES), i, port, random.nextInt(17) - 1));
        while (c.wires.size() < Circuit.MAX_WIRES) c.connect(random.nextInt(Circuit.MAX_NODES), -1 - random.nextInt(6), 0, random.nextInt(17) - 1);
        for (int pan = -400; pan <= 0; pan += 100) {
            CircuitWires r = CircuitWires.route(c, pan, pan / 2, colors(c));
            for (int[] path : r.paths) points(path); // every path is there and runs along the lattice
            r.draw((x1, y1, x2, y2, argb) -> assertTrue(x2 > x1 && y2 > y1), 160, 100, new boolean[c.wires.size()]);
        }
    }

    @Test
    void aDraggedWireBendsHalfWay() {
        assertArrayEquals(new int[] {0, 0, 5, 0, 5, 6, 10, 6}, CircuitWires.elbow(0, 0, 10, 6));
        assertArrayEquals(new int[] {0, 0, 10, 0}, CircuitWires.elbow(0, 0, 10, 0));
        // both layers of both kinds of wire draw without a gap at the corners
        for (int color : new int[] {WHITE, CircuitWires.MULTI, 0xFF000000})
            for (boolean under : new boolean[] {true, false}) {
                Set<Long> px = new HashSet<>();
                CircuitWires.stroke((x1, y1, x2, y2, argb) -> {
                    for (int x = x1; x < x2; x++) for (int y = y1; y < y2; y++) px.add((long) x << 32 | y & 0xFFFFFFFFL);
                }, CircuitWires.elbow(0, 0, 10, 6), color, under, false);
                if (under && color == WHITE) assertTrue(px.isEmpty(), "a bright thin wire has nothing under it");
                else for (long p : new long[] {0, 5L << 32, 5L << 32 | 6, 10L << 32 | 6}) assertTrue(px.contains(p), "corner " + (p >> 32) + "," + (int) p);
            }
    }
}
