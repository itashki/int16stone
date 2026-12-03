package com.int16stone;

import static com.int16stone.GateOp.*;
import static com.int16stone.SignalNetwork.NONE;
import com.int16stone.GateOp.Overflow;
import com.int16stone.GateOp.State;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GateOpTest {
    private static int e(GateOp op, int... in) { return op.eval(in, new State(), 0, Overflow.SATURATE); }
    private static int e(GateOp op, Overflow m, int... in) { return op.eval(in, new State(), 0, m); }

    @Test void ids() {
        assertEquals("signal_shift_left", SHIFT_LEFT.id());
        assertEquals(32, values().length);
        assertEquals(1, NOT.inputs());
        assertEquals("Clock", D_FLIP_FLOP.port(1));
    }

    @Test void bitSplitterSpreadsBits() {
        assertEquals(1, BIT_SPLIT.defaults()[1]);
        assertEquals(0b1010, e(BIT_SPLIT, 0b1010, 255)); // the gate keeps the value; bit() spreads it
        assertEquals(NONE, e(BIT_SPLIT, NONE, 255));
        assertEquals(255, bit(0b1010, 1, 255));
        assertEquals(0, bit(0b1010, 2, 255));
        assertEquals(-7, bit(-32768, 15, -7)); // the sign bit is bit 15
        assertEquals(0, bit(32767, 15, 1));
        assertEquals(1, bit(-1, 0, 1));
        assertEquals(NONE, bit(NONE, 3, 1));
        assertFalse(BIT_SPLIT.inCircuit());
        assertTrue(BIT_AND.inCircuit());
        assertEquals(-1, new Circuit().addNode(BIT_SPLIT, 0, 0));
        assertNull(Circuit.Node.of("BIT_SPLIT").op);
    }

    @Test void bitMergerPacksChannels() {
        int[] ch = new int[16];
        java.util.Arrays.fill(ch, NONE);
        assertEquals(NONE, BIT_MERGE.read(0, ch, -1, BIT_MERGE.defaults()));
        assertEquals(NONE, BIT_MERGE.read(0, null, -1, BIT_MERGE.defaults()));
        ch[0] = 0; // a real zero is a 0 bit, but still a signal
        assertEquals(0, merge(ch));
        ch[1] = 7; ch[3] = -2; // any nonzero value is a 1 bit
        assertEquals(0b1010, BIT_MERGE.read(0, ch, 5, BIT_MERGE.defaults())); // the input channel does not matter
        ch[15] = 1;
        assertEquals((short) 0x800a, merge(ch)); // bit 15 is the sign bit
        assertEquals(0b1010, e(BIT_MERGE, 0b1010));
        assertEquals(NONE, e(BIT_MERGE, NONE));
        for (int v : new int[] {0, 1, 0x1234, -1, -32768, 32767}) {
            int[] split = new int[16];
            for (int k = 0; k < 16; k++) split[k] = bit(v, k, 9);
            assertEquals(v, merge(split)); // undoes the Bit Splitter
        }
        assertFalse(BIT_MERGE.inCircuit());
        assertEquals(-1, new Circuit().addNode(BIT_MERGE, 0, 0));
    }

    @Test void randomStaysInRange() {
        assertEquals(2, RANDOM.inputs());
        for (int i = 0; i < 10000; i++) {
            int v = e(RANDOM, NONE, NONE);
            assertTrue(v != NONE && v >= SignalNetwork.MIN_SIGNAL && v <= SignalNetwork.MAX_SIGNAL);
        }
    }

    @Test void randomHonoursItsRange() {
        for (int i = 0; i < 1000; i++) {
            int v = e(RANDOM, 5, 7);
            assertTrue(v >= 5 && v <= 7);
        }
        int v = e(RANDOM, 9, 3); // swapped bounds still work
        assertTrue(v >= 3 && v <= 9);
        assertEquals(4, e(RANDOM, 4, 4));
    }

    @Test void settingsFillInputsWithoutASignal() {
        assertArrayEquals(new int[] {10, 20, 1}, TIMER.defaults());
        assertArrayEquals(new int[] {NONE, 20}, DELAY.defaults());
        assertFalse(ADD.hasSetting(0));
        assertFalse(DELAY.hasSetting(0));
        assertTrue(DELAY.hasSetting(1));
        assertFalse(TIMER.hasSetting(3));
        int[] in = {NONE, 7, NONE};
        TIMER.fill(in, new int[] {3, 4, 5});
        assertArrayEquals(new int[] {3, 7, 5}, in);
        in = new int[] {NONE, NONE};
        ADD.fill(in, ADD.defaults());
        assertArrayEquals(new int[] {NONE, NONE}, in);
        assertEquals(-5, TIMER.clampSetting(2, -5)); // strength is a signal value
        assertEquals(0, TIMER.clampSetting(0, -5)); // length counts ticks
        assertEquals(MAX_TIMER, DELAY.clampSetting(1, 99999));
        assertEquals(SignalNetwork.MIN_SIGNAL, RANDOM.clampSetting(0, -99999));
    }

    @Test void timerStrength() {
        assertEquals(7, TIMER.eval(new int[] {10, 20, 7}, new State(), 0, Overflow.SATURATE));
        assertEquals(0, TIMER.eval(new int[] {10, 20, 7}, new State(), 10, Overflow.SATURATE));
        assertEquals(-3, TIMER.eval(new int[] {10, 20, -3}, new State(), 0, Overflow.SATURATE));
    }

    private static int d(State st, long time, int a, int ticks) {
        return DELAY.eval(new int[] {a, ticks}, st, time, Overflow.SATURATE);
    }

    @Test void delay() {
        State st = new State();
        assertEquals(NONE, d(st, 100, 5, 3)); // nothing is known of 3 ticks ago
        assertEquals(NONE, d(st, 102, 5, 3));
        assertEquals(5, d(st, 103, 8, 3));
        assertEquals(5, d(st, 103, 9, 3)); // a second run in the same tick replaces that tick's value
        assertEquals(5, d(st, 105, 9, 3));
        assertEquals(9, d(st, 106, NONE, 3));
        assertEquals(9, d(st, 108, NONE, 3));
        assertEquals(NONE, d(st, 109, NONE, 3)); // no signal is delayed too
        assertEquals(4, d(st, 110, 4, 0));
        assertEquals(4, d(st, 111, 4, -7)); // a negative delay is none
    }

    @Test void delayKeepsOnlyWhatItNeeds() {
        State st = new State();
        for (long t = 0; t < 5000; t++) d(st, t, (int) (t % 2), 10);
        assertTrue(st.lineTimes().length <= 12);
        for (long t = 5000; t < 9000; t++) d(st, t, (int) (t % 2), MAX_TIMER);
        assertEquals(MAX_LINE, st.lineTimes().length);
        int rev = st.rev;
        State copy = new State();
        copy.setLine(st.lineTimes(), st.lineValues());
        assertArrayEquals(st.lineValues(), copy.lineValues());
        assertEquals(d(st, 9000, 1, 100), d(copy, 9000, 1, 100));
        assertTrue(st.rev != rev);
        d(st, 9001, 1, 100);
        rev = st.rev;
        d(st, 9002, 1, 0); // shortening the delay drops history
        assertTrue(st.rev != rev);
        assertEquals(1, d(st, 5, 1, 0)); // the clock going back restarts the line
        assertEquals(1, st.lineTimes().length);
    }

    @Test void explodesOnRealZeroOnly() {
        assertTrue(DIVIDE.explodes(new int[] {5, 0}));
        assertTrue(MODULO.explodes(new int[] {5, 0}));
        assertFalse(DIVIDE.explodes(new int[] {5, NONE}));
        assertFalse(MODULO.explodes(new int[] {5, 1}));
        assertFalse(ADD.explodes(new int[] {5, 0}));
    }

    @Test void noneHandling() {
        assertEquals(NONE, e(ADD, NONE, NONE));
        assertEquals(5, e(ADD, 5, NONE));
        assertEquals(NONE, e(NOT, NONE));
        State st = new State();
        st.q = 7;
        assertEquals(7, SR_LATCH.eval(new int[] {NONE, NONE}, st, 0, Overflow.SATURATE)); // a flip-flop keeps emitting what it stores
        assertEquals(7, st.q);
        assertEquals(7, D_FLIP_FLOP.eval(new int[] {NONE, NONE}, st, 0, Overflow.SATURATE));
        assertEquals(7, T_FLIP_FLOP.eval(new int[] {NONE}, st, 0, Overflow.SATURATE));
    }

    @Test void arithmeticOverflow() {
        assertEquals(32767, e(ADD, 30000, 30000));
        assertEquals(-32768, e(ADD, -30000, -30000));
        assertEquals(60000 - 65536, e(ADD, Overflow.WRAP, 30000, 30000));
        assertEquals(32767, e(DIVIDE, -32768, -1));
        assertEquals(-32768, e(DIVIDE, Overflow.WRAP, -32768, -1));
        assertEquals(-3, e(DIVIDE, -7, 2));
        assertEquals(-1, e(MODULO, -7, 3));
        assertEquals(NONE, e(DIVIDE, 5, 0));
        assertEquals(NONE, e(MODULO, 5, 0));
        assertEquals(32767, e(MULTIPLY, 300, 300));
        assertEquals(-32768, e(MULTIPLY, -32768, 1));
        assertEquals(-8, e(SUBTRACT, -5, 3));
    }

    @Test void logic() {
        assertEquals(0, e(AND, 0, 5));
        assertEquals(7, e(AND, 3, 7));
        assertEquals(5, e(OR, 0, 5));
        assertEquals(3, e(OR, 3, 5));
        assertEquals(5, e(XOR, 0, 5));
        assertEquals(0, e(XOR, 2, 5));
        assertEquals(1, e(NOT, 0));
        assertEquals(1, e(NOR, 0, 0));
        assertEquals(1, e(NAND, 1, 0));
        assertEquals(1, e(EQUAL, 4, 4));
        assertEquals(1, e(IMPLIES, 0, 9));
        assertEquals(9, e(IMPLIES, 2, 9));
        assertEquals(1, e(GREATER, 3, -3));
        assertEquals(0, e(GREATER, 3, 3));
        assertEquals(1, e(GREATER_EQUAL, 3, 3));
        assertEquals(0, e(GREATER_EQUAL, 2, 3));
        assertEquals(1, e(LESS, -4, 2));
        assertEquals(0, e(LESS, 2, 2));
        assertEquals(1, e(LESS_EQUAL, 2, 2));
        assertEquals(0, e(LESS_EQUAL, 3, 2));
        assertEquals(1, e(NOT_EQUAL, 1, 2));
        assertEquals(0, e(NOT_EQUAL, 4, 4));
        assertEquals(1, e(NOT_EQUAL, NONE, 1));
    }

    @Test void bitwise() {
        assertEquals(0b0100, e(BIT_AND, 0b0110, 0b1100));
        assertEquals(0b1110, e(BIT_OR, 0b0110, 0b1100));
        assertEquals(0b1010, e(BIT_XOR, 0b0110, 0b1100));
        assertEquals(-1, e(BIT_NOT, 0));
        assertEquals(8, e(SHIFT_LEFT, 1, 3));
        assertEquals(32767, e(SHIFT_LEFT, 1, 99));
        assertEquals(-32768, e(SHIFT_LEFT, Overflow.WRAP, 1, 15));
        assertEquals(-2, e(SHIFT_RIGHT, -8, 2));
        assertEquals(-8, e(SHIFT_RIGHT, -8, -4));
        assertEquals(-1, e(SHIFT_RIGHT, -8, 99));
    }

    @Test void newFlipFlopEmitsNoSignal() {
        assertEquals(NONE, SR_LATCH.eval(new int[] {NONE, NONE}, new State(), 0, Overflow.SATURATE));
        assertEquals(NONE, SR_LATCH.eval(new int[] {0, 0}, new State(), 0, Overflow.SATURATE));
        assertEquals(NONE, D_FLIP_FLOP.eval(new int[] {5, 0}, new State(), 0, Overflow.SATURATE));
        assertEquals(NONE, T_FLIP_FLOP.eval(new int[] {0}, new State(), 0, Overflow.SATURATE));
        assertEquals(7, T_FLIP_FLOP.eval(new int[] {7}, new State(), 0, Overflow.SATURATE)); // first edge stores T
    }

    @Test void srLatch() {
        State st = new State();
        int[] set = {-42, 0}, reset = {0, 1}, hold = {0, 0}, both = {1, 1};
        assertEquals(-42, SR_LATCH.eval(set, st, 0, Overflow.SATURATE)); // stores the value on S
        assertEquals(-42, SR_LATCH.eval(hold, st, 0, Overflow.SATURATE));
        assertEquals(9, SR_LATCH.eval(new int[] {9, 0}, st, 0, Overflow.SATURATE)); // a new S value replaces it
        assertEquals(0, SR_LATCH.eval(reset, st, 0, Overflow.SATURATE));
        assertEquals(0, SR_LATCH.eval(both, st, 0, Overflow.SATURATE));
    }

    @Test void dFlipFlop() {
        State st = new State();
        assertEquals(NONE, D_FLIP_FLOP.eval(new int[] {5, 0}, st, 0, Overflow.SATURATE));
        assertEquals(5, D_FLIP_FLOP.eval(new int[] {5, 1}, st, 0, Overflow.SATURATE));
        assertEquals(5, D_FLIP_FLOP.eval(new int[] {9, 1}, st, 0, Overflow.SATURATE));
        D_FLIP_FLOP.eval(new int[] {9, NONE}, st, 0, Overflow.SATURATE);
        assertEquals(9, D_FLIP_FLOP.eval(new int[] {9, 2}, st, 0, Overflow.SATURATE));
    }

    @Test void tFlipFlop() {
        State st = new State();
        assertEquals(300, T_FLIP_FLOP.eval(new int[] {300}, st, 0, Overflow.SATURATE)); // toggles on to the value on T
        assertEquals(300, T_FLIP_FLOP.eval(new int[] {5}, st, 0, Overflow.SATURATE));
        assertEquals(300, T_FLIP_FLOP.eval(new int[] {0}, st, 0, Overflow.SATURATE));
        assertEquals(0, T_FLIP_FLOP.eval(new int[] {5}, st, 0, Overflow.SATURATE));
        T_FLIP_FLOP.eval(new int[] {NONE}, st, 0, Overflow.SATURATE);
        assertEquals(-5, T_FLIP_FLOP.eval(new int[] {-5}, st, 0, Overflow.SATURATE));
    }

    private static int t(long time, int length, int period) {
        return TIMER.eval(new int[] {length, period, 1}, new State(), time, Overflow.SATURATE);
    }

    @Test void timer() {
        assertEquals(1, t(0, 10, 20));
        assertEquals(1, t(9, 10, 20));
        assertEquals(0, t(10, 10, 20));
        assertEquals(1, t(20, 10, 20));
        assertEquals(0, t(5, 0, 20));
        assertEquals(0, t(5, 5, 0));
        assertEquals(1, t(5, 20, 20));
        assertEquals(1, t(5, 99, 20));
        // period 5 and length 1: length raised to 2; period 5 kept
        assertEquals(1, t(1, 1, 5));
        assertEquals(0, t(2, 1, 5));
        // period 6, length 5: clamped to period - 2 = 4
        assertEquals(1, t(3, 5, 6));
        assertEquals(0, t(4, 5, 6));
        // period 3 raised to 4, length 2
        assertEquals(0, t(2, 2, 3));
    }

    @Test void timerWindow() {
        assertArrayEquals(new int[] {0, 1}, GateOp.timerWindow(0, 20));
        assertArrayEquals(new int[] {0, 1}, GateOp.timerWindow(5, 0));
        assertArrayEquals(new int[] {1, 1}, GateOp.timerWindow(20, 20));
        assertArrayEquals(new int[] {2, 20}, GateOp.timerWindow(1, 20));
        assertArrayEquals(new int[] {18, 20}, GateOp.timerWindow(19, 20));
        assertArrayEquals(new int[] {2, 4}, GateOp.timerWindow(2, 3));
    }

    @Test
    void readPicksTheChannelThenTheSetting() {
        int[] signals = new int[SignalNetwork.CHANNELS];
        java.util.Arrays.fill(signals, NONE);
        signals[3] = 7;
        signals[5] = 9;
        int[] settings = GateOp.TIMER.defaults();
        assertEquals(9, GateOp.TIMER.read(0, signals, -1, settings)); // all channels: the biggest
        assertEquals(7, GateOp.TIMER.read(0, signals, 3, settings));
        assertEquals(10, GateOp.TIMER.read(0, signals, 4, settings)); // no signal there: the setting
        assertEquals(20, GateOp.TIMER.read(1, null, -1, settings));
        assertEquals(NONE, GateOp.ADD.read(0, signals, 4, GateOp.ADD.defaults())); // no setting to fall back on
    }
}
