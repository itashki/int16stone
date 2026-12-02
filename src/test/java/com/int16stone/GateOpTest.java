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
        assertEquals(29, values().length);
        assertEquals(1, NOT.inputs());
        assertEquals("Clock", D_FLIP_FLOP.port(1));
    }

    @Test void randomStaysInRangeAndHasNoInputs() {
        assertEquals(0, RANDOM.inputs());
        for (int i = 0; i < 10000; i++) {
            int v = e(RANDOM);
            assertTrue(v != NONE && v >= SignalNetwork.MIN_SIGNAL && v <= SignalNetwork.MAX_SIGNAL);
        }
    }

    @Test void randomHonoursItsRange() {
        State st = new State();
        st.lo = 5;
        st.hi = 7;
        for (int i = 0; i < 1000; i++) {
            int v = RANDOM.eval(new int[0], st, 0, Overflow.SATURATE);
            assertTrue(v >= 5 && v <= 7);
        }
        st.lo = 9;
        st.hi = 3; // swapped bounds still work
        int v = RANDOM.eval(new int[0], st, 0, Overflow.SATURATE);
        assertTrue(v >= 3 && v <= 9);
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
        st.q = 1;
        assertEquals(NONE, SR_LATCH.eval(new int[] {NONE, NONE}, st, 0, Overflow.SATURATE));
        assertEquals(1, st.q);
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

    @Test void srLatch() {
        State st = new State();
        int[] set = {1, 0}, reset = {0, 1}, hold = {0, 0}, both = {1, 1};
        assertEquals(1, SR_LATCH.eval(set, st, 0, Overflow.SATURATE));
        assertEquals(1, SR_LATCH.eval(hold, st, 0, Overflow.SATURATE));
        assertEquals(0, SR_LATCH.eval(reset, st, 0, Overflow.SATURATE));
        assertEquals(0, SR_LATCH.eval(both, st, 0, Overflow.SATURATE));
    }

    @Test void dFlipFlop() {
        State st = new State();
        assertEquals(0, D_FLIP_FLOP.eval(new int[] {5, 0}, st, 0, Overflow.SATURATE));
        assertEquals(5, D_FLIP_FLOP.eval(new int[] {5, 1}, st, 0, Overflow.SATURATE));
        assertEquals(5, D_FLIP_FLOP.eval(new int[] {9, 1}, st, 0, Overflow.SATURATE));
        D_FLIP_FLOP.eval(new int[] {9, NONE}, st, 0, Overflow.SATURATE);
        assertEquals(9, D_FLIP_FLOP.eval(new int[] {9, 2}, st, 0, Overflow.SATURATE));
    }

    @Test void tFlipFlop() {
        State st = new State();
        assertEquals(1, T_FLIP_FLOP.eval(new int[] {1}, st, 0, Overflow.SATURATE));
        assertEquals(1, T_FLIP_FLOP.eval(new int[] {1}, st, 0, Overflow.SATURATE));
        assertEquals(1, T_FLIP_FLOP.eval(new int[] {0}, st, 0, Overflow.SATURATE));
        assertEquals(0, T_FLIP_FLOP.eval(new int[] {1}, st, 0, Overflow.SATURATE));
    }

    private static int t(long time, int length, int period) {
        return TIMER.eval(new int[] {length, period}, new State(), time, Overflow.SATURATE);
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
}
