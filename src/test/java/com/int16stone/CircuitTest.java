package com.int16stone;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class CircuitTest {
    private static final int NONE = SignalNetwork.NONE;
    private static final GateOp.Overflow SAT = GateOp.Overflow.SATURATE;

    private static int[][] noInputs() {
        int[][] in = new int[6][16];
        for (int[] r : in) Arrays.fill(r, NONE);
        return in;
    }

    private static int t(int s) { return -s - 1; }

    @Test
    void terminalChannelAndAll() {
        int[][] in = noInputs();
        in[2][3] = 7;
        in[2][9] = 4;
        Circuit c = new Circuit();
        c.connect(t(2), t(4), 0, 3); // channel 3 -> channel 3 only
        assertTrue(c.tick(in, 0, SAT) == false);
        assertEquals(7, c.outputs()[4][3]);
        assertEquals(NONE, c.outputs()[4][9]);

        c = new Circuit();
        c.connect(t(2), t(4), 0, -1); // all -> all: the max on every channel
        c.tick(in, 0, SAT);
        for (int ch = 0; ch < 16; ch++) assertEquals(7, c.outputs()[4][ch]);

        c = new Circuit();
        c.connect(t(2), t(4), 0, 9); // sink on one channel from the source's channel 9
        c.tick(in, 0, SAT);
        assertEquals(4, c.outputs()[4][9]);
        assertEquals(NONE, c.outputs()[4][3]);
    }

    @Test
    void sharedOutputChannelTakesMax() {
        int[][] in = noInputs();
        in[0][0] = 3;
        in[1][0] = 8;
        Circuit c = new Circuit();
        c.connect(t(0), t(5), 0, 0);
        c.connect(t(1), t(5), 0, 0);
        c.tick(in, 0, SAT);
        assertEquals(8, c.outputs()[5][0]);
    }

    @Test
    void chainSettlesInOneTick() {
        Circuit c = new Circuit();
        int e1 = c.addNode(null, 0, 0), e2 = c.addNode(null, 0, 0);
        int add = c.addNode(GateOp.ADD, 0, 0), mul = c.addNode(GateOp.MULTIPLY, 0, 0);
        c.setEmitter(e1, 2);
        c.setEmitter(e2, 3);
        c.connect(e1, add, 0, -1);
        c.connect(e2, add, 1, -1);
        c.connect(add, mul, 0, -1);
        c.connect(add, mul, 1, -1);
        c.connect(mul, t(1), 0, -1);
        c.tick(noInputs(), 10, SAT);
        assertEquals(25, c.outputs()[1][0]);
    }

    @Test
    void holdsForTwoTicksThenApplies() {
        Circuit c = new Circuit();
        int e = c.addNode(null, 0, 0);
        c.setEmitter(e, 1);
        c.connect(e, t(0), 0, -1);
        c.tick(noInputs(), 10, SAT);
        assertEquals(1, c.outputs()[0][0]);
        c.setEmitter(e, 2);
        c.tick(noInputs(), 11, SAT);
        assertEquals(1, c.outputs()[0][0]);
        c.tick(noInputs(), 12, SAT);
        assertEquals(2, c.outputs()[0][0]);
    }

    @Test
    void srLatchFromNorFeedbackTerminates() {
        Circuit c = new Circuit();
        int n1 = c.addNode(GateOp.NOR, 0, 0), n2 = c.addNode(GateOp.NOR, 0, 0);
        int[][] in = noInputs();
        in[0][0] = 0;
        in[1][0] = 0;
        c.connect(t(0), n1, 0, 0);
        c.connect(n2, n1, 1, -1);
        c.connect(n1, n2, 0, -1);
        c.connect(t(1), n2, 1, 0);
        c.connect(n1, t(2), 0, -1);
        c.tick(in, 10, SAT);
        assertEquals(1, c.nodes.get(n1).output);
        assertEquals(0, c.nodes.get(n2).output);
        assertEquals(1, c.outputs()[2][5]);
    }

    @Test
    void timerWithAndWithoutOverride() {
        Circuit c = new Circuit();
        int tm = c.addNode(GateOp.TIMER, 0, 0);
        c.connect(tm, t(0), 0, -1);
        c.tick(noInputs(), 15, SAT); // 15 % 20 >= 10
        assertEquals(0, c.outputs()[0][0]);

        c = new Circuit();
        int e = c.addNode(null, 0, 0); // before the timer: a node changes once per tick, so list order matters
        tm = c.addNode(GateOp.TIMER, 0, 0);
        c.setEmitter(e, 25); // length >= period: always on
        c.connect(e, tm, 0, -1);
        c.connect(tm, t(0), 0, -1);
        c.tick(noInputs(), 15, SAT);
        assertEquals(1, c.outputs()[0][0]);
    }

    @Test
    void timerStrengthRandomRangeAndDelayTakeWiredInputs() {
        Circuit c = new Circuit();
        int e = c.addNode(null, 0, 0), tm = c.addNode(GateOp.TIMER, 0, 0), r = c.addNode(GateOp.RANDOM, 0, 0), d = c.addNode(GateOp.DELAY, 0, 0);
        c.setEmitter(e, 7);
        assertTrue(c.connect(e, tm, 2, -1)); // strength
        assertTrue(c.connect(e, r, 0, -1));
        assertTrue(c.connect(e, r, 1, -1)); // min = max = 7
        assertTrue(c.connect(e, d, 0, -1));
        assertTrue(c.connect(e, d, 1, -1)); // 7 delayed by 7 ticks
        c.connect(tm, t(0), 0, -1);
        c.connect(r, t(1), 0, -1);
        c.connect(d, t(2), 0, -1);
        c.tick(noInputs(), 100, SAT);
        assertEquals(7, c.outputs()[0][0]);
        assertEquals(7, c.outputs()[1][0]);
        assertEquals(NONE, c.outputs()[2][0]);
        assertTrue(c.changed);
        for (long time = 101; time < 107; time++) c.tick(noInputs(), time, SAT);
        assertEquals(NONE, c.outputs()[2][0]);
        c.tick(noInputs(), 107, SAT);
        assertEquals(7, c.outputs()[2][0]);
        c.tick(noInputs(), 108, SAT);
        assertFalse(c.changed); // a steady delay leaves nothing to save
        assertFalse(c.connect(e, tm, 3, -1));
    }

    @Test
    void everySettingOfAGateIsTheNodesOwn() {
        Circuit c = new Circuit();
        int tm = c.addNode(GateOp.TIMER, 0, 0), r = c.addNode(GateOp.RANDOM, 0, 0), d = c.addNode(GateOp.DELAY, 0, 0), add = c.addNode(GateOp.ADD, 0, 0);
        assertArrayEquals(GateOp.TIMER.defaults(), c.nodes.get(tm).settings);
        c.setTimer(tm, 30, 20); // always on
        c.setSetting(tm, 2, -12);
        c.setSetting(r, 0, 5);
        c.setSetting(r, 1, 5);
        c.setSetting(d, 1, 3);
        c.setSetting(d, 0, 9); // A has no setting
        c.setSetting(add, 0, 9);
        c.setSetting(d, 1, -4);
        assertEquals(0, c.nodes.get(d).settings[1]); // ticks are never negative
        c.setSetting(d, 1, 3);
        assertEquals(NONE, c.nodes.get(d).settings[0]);
        assertEquals(NONE, c.nodes.get(add).settings[0]);
        c.connect(tm, d, 0, -1);
        c.connect(tm, t(0), 0, -1);
        c.connect(r, t(1), 0, -1);
        c.connect(d, t(2), 0, -1);
        c.tick(noInputs(), 50, SAT);
        assertEquals(-12, c.outputs()[0][0]);
        assertEquals(5, c.outputs()[1][0]);
        assertEquals(NONE, c.outputs()[2][0]);
        for (long time = 51; time < 54; time++) c.tick(noInputs(), time, SAT);
        assertEquals(-12, c.outputs()[2][0]);
        // loaded settings are brought into range and to the gate's size
        c.nodes.get(tm).settings = new int[] {-1, 99999};
        c.nodes.get(r).settings = null;
        c.sanitize();
        assertArrayEquals(new int[] {0, GateOp.MAX_TIMER, 1}, c.nodes.get(tm).settings);
        assertArrayEquals(GateOp.RANDOM.defaults(), c.nodes.get(r).settings);
    }

    @Test
    void randomChangesAtMostEveryTwoTicks() {
        Circuit c = new Circuit();
        int r = c.addNode(GateOp.RANDOM, 0, 0);
        c.connect(r, t(0), 0, -1);
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        int prev = NONE;
        long lastChange = -10;
        for (long time = 10; time < 30; time++) {
            c.tick(noInputs(), time, SAT);
            int v = c.outputs()[0][0];
            seen.add(v);
            if (v != prev) {
                assertTrue(time - lastChange >= 2);
                lastChange = time;
                prev = v;
            }
        }
        assertTrue(seen.size() > 1);
    }

    @Test
    void explodesOnRealZeroDivisorOnly() {
        Circuit c = new Circuit();
        int e = c.addNode(null, 0, 0);
        int d = c.addNode(GateOp.DIVIDE, 0, 0);
        assertFalse(c.tick(noInputs(), 0, SAT)); // fresh and unwired
        c.connect(e, d, 1, -1);
        assertTrue(c.tick(noInputs(), 1, SAT)); // emitter value 0
        c.setEmitter(e, 2);
        assertFalse(c.tick(noInputs(), 3, SAT)); // the change waits out the 2-tick hold
        c.connect(t(0), d, 1, 0); // replaces the emitter wire; NONE on B
        assertFalse(c.tick(noInputs(), 5, SAT));
        int[][] in = noInputs();
        in[0][0] = 0;
        assertTrue(c.tick(in, 6, SAT));
    }

    @Test
    void modulo0Explodes() {
        Circuit c = new Circuit();
        int m = c.addNode(GateOp.MODULO, 0, 0), e = c.addNode(null, 0, 0);
        c.setEmitter(e, 0);
        c.connect(e, m, 0, -1);
        c.connect(e, m, 1, -1);
        assertTrue(c.tick(noInputs(), 0, SAT));
    }

    @Test
    void signsAreFreePerFace() {
        Circuit c = new Circuit();
        c.setSign(0, 1);
        assertArrayEquals(new int[] {1, 1, 2, 3, 4, 5}, c.signs);
        c.setSign(5, 5); // already there
        c.setSign(9, 0); // bad face
        c.setSign(2, 6); // bad sign
        assertArrayEquals(new int[] {1, 1, 2, 3, 4, 5}, c.signs);
    }

    @Test
    void signInputsMaxesSharedSigns() {
        Circuit c = new Circuit();
        c.setSign(1, 0); // faces 0 and 1 carry sign 0
        int[][] face = noInputs();
        face[0][2] = 3;
        face[1][2] = 8;
        face[1][4] = 1;
        face[2] = null;
        int[][] in = c.signInputs(face);
        assertEquals(8, in[0][2]);
        assertEquals(1, in[0][4]);
        assertEquals(NONE, in[0][0]);
        assertEquals(NONE, in[1][2]); // unused sign
        assertEquals(NONE, in[2][0]); // null row
        in[0][2] = 99;
        assertEquals(3, face[0][2]); // not aliased
        assertNotSame(in[3], face[3]);
    }

    @Test
    void reconnectingAPairReplacesItsWire() {
        Circuit c = new Circuit();
        c.connect(t(0), t(1), 0, 3);
        c.connect(t(0), t(1), 0, 9);
        assertEquals(java.util.List.of(new Circuit.Wire(-1, -2, 0, 9)), c.wires);
        int n = c.addNode(GateOp.ADD, 0, 0), e = c.addNode(null, 0, 0);
        c.connect(e, n, 0, -1);
        c.connect(e, n, 1, -1); // one output into both ports of a gate: two wires
        assertEquals(3, c.wires.size());
    }

    @Test
    void removeNodeReindexesWires() {
        Circuit c = new Circuit();
        int a = c.addNode(null, 0, 0), b = c.addNode(GateOp.NOT, 0, 0), d = c.addNode(GateOp.NOT, 0, 0);
        c.connect(a, b, 0, -1);
        c.connect(b, d, 0, -1);
        c.connect(d, t(0), 0, -1);
        c.removeNode(b);
        assertEquals(2, c.nodes.size());
        assertEquals(java.util.List.of(new Circuit.Wire(1, -1, 0, -1)), c.wires);
    }

    @Test
    void clearPinAndReplace() {
        Circuit c = new Circuit();
        int a = c.addNode(null, 0, 0), b = c.addNode(null, 0, 0), n = c.addNode(GateOp.NOT, 0, 0);
        c.connect(a, n, 0, -1);
        c.connect(b, n, 0, -1); // replaces
        assertEquals(1, c.wires.size());
        assertEquals(b, c.wires.get(0).from());
        c.clearPin(false, n, 0);
        assertTrue(c.wires.isEmpty());
    }

    @Test
    void freshStateAndMissingOutput() {
        Circuit c = new Circuit();
        int n = c.addNode(GateOp.ADD, 0, 0);
        assertEquals(NONE, c.nodes.get(n).output);
        assertEquals(NONE, Circuit.Node.of("ADD").output); // as loaded without an output key
        int e = c.addNode(null, 0, 0);
        c.setEmitter(e, 4);
        c.connect(e, n, 0, -1);
        c.tick(noInputs(), 0, SAT);
        c.reset();
        assertEquals(NONE, c.nodes.get(n).output);
        assertEquals(NONE, c.outputs()[0][0]);
        assertTrue(c.nodes.get(n).last < -1000000);
    }

    @Test
    void sanitizeRules() {
        Circuit c = new Circuit();
        c.signs[0] = 3; // shared signs stay
        c.signs[1] = 9; // out of range
        c.nodes.add(Circuit.Node.of("BOGUS"));
        Circuit.Node e = Circuit.Node.of("EMITTER");
        e.x = 99999;
        e.value = 99999;
        c.nodes.add(e);
        Circuit.Node add = Circuit.Node.of("ADD");
        add.output = 70000;
        add.settings = new int[] {-5}; // a gate without settings keeps none
        c.nodes.add(add);
        // after dropping BOGUS: emitter = 0, ADD = 1
        c.wires.add(new Circuit.Wire(1, 2, 0, -1)); // first wire into ADD port 0 (old indices: 1 -> 2)
        c.wires.add(new Circuit.Wire(-1, 2, 0, -1)); // second into the same port
        c.wires.add(new Circuit.Wire(1, 2, 0, -1)); // duplicate
        c.wires.add(new Circuit.Wire(-1, 1, 0, -1)); // into the emitter
        c.wires.add(new Circuit.Wire(2, 2, 2, -1)); // port out of range
        c.wires.add(new Circuit.Wire(9, 2, 1, -1)); // source out of range
        c.wires.add(new Circuit.Wire(2, -7, 0, -1)); // terminal out of range
        c.wires.add(new Circuit.Wire(2, -1, 0, 16)); // channel out of range
        c.wires.add(new Circuit.Wire(0, 2, 1, -1)); // from the dropped node
        c.wires.add(new Circuit.Wire(2, -2, 5, 4)); // good, terminal sink port normalised
        c.sanitize();
        assertArrayEquals(new int[] {3, 1, 2, 3, 4, 5}, c.signs);
        assertEquals(2, c.nodes.size());
        assertEquals(Circuit.LIMIT, c.nodes.get(0).x);
        assertEquals(Short.MAX_VALUE, c.nodes.get(0).value);
        assertEquals(Short.MAX_VALUE, c.nodes.get(1).output);
        assertArrayEquals(GateOp.ADD.defaults(), c.nodes.get(1).settings);
        assertEquals(java.util.List.of(new Circuit.Wire(0, 1, 0, -1), new Circuit.Wire(1, -2, 0, 4)), c.wires);
    }

    @Test
    void sanitizeCaps() {
        Circuit c = new Circuit();
        for (int i = 0; i < 70; i++) c.nodes.add(Circuit.Node.of("NOT"));
        for (int i = 0; i < 300; i++) c.wires.add(new Circuit.Wire(i % 64, -1 - i / 64, 0, i / 64));
        c.sanitize();
        assertEquals(64, c.nodes.size());
        assertEquals(256, c.wires.size());
    }

    @Test
    void memorySurvivesDeleteByIdAndIdsAreNotReused() {
        Circuit c = new Circuit();
        c.addNode(null, 0, 0);
        int a = c.addNode(GateOp.NOT, 0, 0), sr = c.addNode(GateOp.SR_LATCH, 0, 0);
        c.nodes.get(sr).st.q = 7;
        c.nodes.get(sr).output = 7;
        Circuit d = new Circuit();
        d.nextId = c.nextId;
        for (Circuit.Node n : c.nodes) { Circuit.Node m = Circuit.Node.of(n.kind()); m.id = n.id; d.nodes.add(m); }
        d.removeNode(a);
        d.keepRuntime(c);
        assertEquals(c.nodes.get(sr).id, d.nodes.get(1).id);
        assertEquals(7, d.nodes.get(1).output);
        assertEquals(7, d.nodes.get(1).st.q);
        assertEquals(3, d.nodes.get(d.addNode(null, 0, 0)).id);
    }

    @Test
    void applyRuntimeCopiesOnlyRuntime() {
        Circuit a = new Circuit();
        int e = a.addNode(null, 1, 2), t = a.addNode(GateOp.TIMER, 3, 4);
        a.nodes.get(e).value = 5;
        a.connect(e, -1, 0, 0);
        a.connect(e, t, 0, -1);
        Circuit b = new Circuit();
        b.nextId = a.nextId;
        for (Circuit.Node n : a.nodes) { Circuit.Node m = Circuit.Node.of(n.kind()); m.id = n.id; m.value = n.value; m.x = n.x; m.y = n.y; b.nodes.add(m); }
        b.wires = new java.util.ArrayList<>(a.wires);
        int[][] in = new int[6][SignalNetwork.CHANNELS];
        for (int[] r : in) Arrays.fill(r, NONE);
        for (long time = 0; time < 5; time++) b.tick(in, time, GateOp.Overflow.WRAP);
        Circuit.Runtime r = b.runtime();
        int[] ids = Arrays.copyOf(r.ids(), r.ids().length + 1);
        ids[ids.length - 1] = 99; // unknown id, ignored
        a.applyRuntime(new Circuit.Runtime(ids, Arrays.copyOf(r.output(), r.ids().length + 1), Arrays.copyOf(r.last(), r.ids().length + 1), Arrays.copyOf(r.q(), r.ids().length + 1), Arrays.copyOf(r.prev(), r.ids().length + 1), r.out()));
        assertArrayEquals(b.outputs(), a.outputs());
        for (int i = 0; i < 2; i++) {
            assertEquals(b.nodes.get(i).output, a.nodes.get(i).output);
            assertEquals(b.nodes.get(i).last, a.nodes.get(i).last);
            assertEquals(b.nodes.get(i).st.q, a.nodes.get(i).st.q);
            assertEquals(b.nodes.get(i).st.prev, a.nodes.get(i).st.prev);
        }
        assertEquals(2, a.nodes.size());
        assertEquals(2, a.wires.size());
        assertEquals(5, a.nodes.get(e).value);
    }

    @Test
    void keepRuntimeNeedsSameKind() {
        Circuit old = new Circuit(), c = new Circuit();
        old.addNode(GateOp.DIVIDE, 0, 0);
        old.nodes.get(0).output = 0;
        c.addNode(GateOp.ADD, 0, 0);
        c.keepRuntime(old);
        assertEquals(NONE, c.nodes.get(0).output);
    }

    @Test
    void sanitizeRepairsIds() {
        Circuit c = new Circuit();
        for (int id : new int[] {5, 5, -1}) { Circuit.Node n = Circuit.Node.of("EMITTER"); n.id = id; c.nodes.add(n); }
        c.sanitize();
        assertEquals(5, c.nodes.get(0).id);
        assertEquals(6, c.nodes.get(1).id);
        assertEquals(7, c.nodes.get(2).id);
        assertEquals(8, c.nextId);
    }

    @Test
    void moveNodeClamps() {
        Circuit c = new Circuit();
        int e = c.addNode(null, 1, 2);
        c.moveNode(e, 99999, -99999);
        assertEquals(Circuit.LIMIT, c.nodes.get(e).x);
        assertEquals(-Circuit.LIMIT, c.nodes.get(e).y);
        c.moveNode(5, 0, 0);
    }

    @Test
    void nodeInputsTimerOverrideAndUnwiredPort() {
        Circuit c = new Circuit();
        int a = c.addNode(null, 0, 0), tm = c.addNode(GateOp.TIMER, 0, 0);
        c.nodes.get(a).value = 7;
        c.nodes.get(a).output = 7;
        c.setTimer(tm, 3, 9);
        assertArrayEquals(new int[] {3, 9, 1}, c.nodeInputs(tm, noInputs()));
        c.connect(a, tm, 1, -1);
        assertArrayEquals(new int[] {3, 7, 1}, c.nodeInputs(tm, noInputs()));
        int add = c.addNode(GateOp.ADD, 0, 0);
        assertArrayEquals(new int[] {NONE, NONE}, c.nodeInputs(add, noInputs()));
    }

    @Test
    void remapFacesMovesSignsWithTheirFaces() {
        Circuit c = new Circuit();
        c.remapFaces(f -> f); // identity
        assertArrayEquals(new int[] {0, 1, 2, 3, 4, 5}, c.signs);
        int[] yTurn = {0, 1, 5, 4, 2, 3}; // north to east to south to west to north
        c.remapFaces(f -> yTurn[f]);
        assertArrayEquals(new int[] {0, 1, 4, 5, 3, 2}, c.signs);
        int[] mirror = {0, 1, 2, 3, 5, 4}; // west and east swap
        c.remapFaces(f -> mirror[f]);
        assertArrayEquals(new int[] {0, 1, 4, 5, 2, 3}, c.signs);
    }

    @Test
    void sanitizeCutsHugeInputFirst() {
        Circuit c = new Circuit();
        for (int i = 0; i < 100_000; i++) {
            c.nodes.add(Circuit.Node.of("BOGUS"));
            c.wires.add(new Circuit.Wire(i, i + 1, 0, -1));
        }
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(2), c::sanitize);
        assertTrue(c.nodes.size() <= Circuit.MAX_NODES && c.wires.size() <= Circuit.MAX_WIRES);
    }

    @Test
    void sanitizeKeepsFirstNodesAndTheirWires() {
        Circuit c = new Circuit();
        for (int i = 0; i < 70; i++) c.nodes.add(Circuit.Node.of("NOT"));
        c.wires.add(new Circuit.Wire(0, 1, 0, -1));
        c.wires.add(new Circuit.Wire(62, 63, 0, -1));
        for (int i = 60; i < 69; i++) c.wires.add(new Circuit.Wire(i, i + 1, 0, -1));
        c.sanitize();
        assertEquals(64, c.nodes.size());
        assertEquals(java.util.List.of(new Circuit.Wire(0, 1, 0, -1), new Circuit.Wire(62, 63, 0, -1), new Circuit.Wire(60, 61, 0, -1), new Circuit.Wire(61, 62, 0, -1)), c.wires);
    }

    @Test
    void futureTimestampsDoNotFreezeNodes() {
        Circuit c = new Circuit();
        int e = c.addNode(null, 0, 0), n = c.addNode(GateOp.NOT, 0, 0);
        c.connect(e, n, 0, -1);
        c.nodes.get(e).last = c.nodes.get(n).last = 1_000_000;
        c.tick(noInputs(), 10, SAT);
        assertEquals(0, c.nodes.get(e).output);
        assertNotEquals(NONE, c.nodes.get(n).output);
    }

    @Test
    void worstOrderFullCircuitSettlesAndTicksFast() {
        // 63 NOTs, each fed by the next node, behind a timer: every node changes in one tick, in the worst order
        Circuit c = new Circuit();
        for (int i = 0; i < 63; i++) c.addNode(GateOp.NOT, 0, 0);
        c.setTimer(c.addNode(GateOp.TIMER, 0, 0), 2, 4);
        for (int i = 0; i < 63; i++) assertTrue(c.connect(i + 1, i, 0, -1));
        for (int k = 0; c.wires.size() < Circuit.MAX_WIRES; k++) c.connect(k % 64, t(k / 64), 0, k % 16);
        c.tick(noInputs(), 0, SAT);
        for (int i = 0; i < 64; i++) assertEquals((63 - i) % 2 == 0 ? 1 : 0, c.nodes.get(i).output, "node " + i);
        // 4 s before the input wires were indexed per tick, about 0.3 s after
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(2), () -> {
            for (long time = 2; time < 4002; time++) c.tick(noInputs(), time, SAT);
        });
    }

    @Test
    void tickReportsWhetherStateChanged() {
        Circuit c = new Circuit();
        int e = c.addNode(null, 0, 0), ff = c.addNode(GateOp.T_FLIP_FLOP, 0, 0);
        c.connect(e, ff, 0, -1);
        c.tick(noInputs(), 0, SAT);
        assertTrue(c.changed); // outputs appeared
        c.tick(noInputs(), 5, SAT);
        assertFalse(c.changed); // settled: nothing to save
        c.setEmitter(e, 1);
        c.tick(noInputs(), 10, SAT);
        assertTrue(c.changed);
        c.tick(noInputs(), 15, SAT);
        assertFalse(c.changed);
    }

    @Test
    void ancientTimestampDoesNotFreezeNodes() {
        Circuit c = new Circuit();
        int e = c.addNode(null, 0, 0);
        c.nodes.get(e).last = Long.MIN_VALUE; // time - last would overflow to a negative, "held" forever
        c.sanitize();
        c.tick(noInputs(), 10, SAT);
        assertEquals(0, c.nodes.get(e).output);
    }

    @Test
    void sanitizeKeepsAFlipFlopThatStoredNothing() {
        Circuit c = new Circuit();
        c.addNode(GateOp.SR_LATCH, 0, 0);
        c.sanitize(); // runs on every load
        assertEquals(SignalNetwork.NONE, c.nodes.get(0).st.q);
        c.nodes.get(0).st.q = 99999;
        c.sanitize();
        assertEquals(SignalNetwork.MAX_SIGNAL, c.nodes.get(0).st.q);
    }
}
