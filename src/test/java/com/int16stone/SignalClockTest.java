package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class SignalClockTest {
    private static final int GATES = 5000, TICKS = 40;

    /**
     * A chain of NOT gates ticked as the gate block entity ticks them, in the given order; the head's input turns on at
     * {@code flip}. Returns the game time each gate's output last changed. The loop nests nothing however long the chain is.
     */
    private static long[] run(boolean reverse, long flip) {
        int[] output = new int[GATES];
        Arrays.fill(output, SignalNetwork.NONE);
        long[] changed = new long[GATES];
        SignalClock.Latch[] latch = new SignalClock.Latch[GATES];
        for (int i = 0; i < GATES; i++) latch[i] = new SignalClock.Latch();
        for (long t = 0; t < flip + 2L * GATES + TICKS; t++) {
            for (int k = 0; k < GATES; k++) {
                int i = reverse ? GATES - 1 - k : k;
                if (SignalClock.samples(t)) {
                    int in = i == 0 ? (t >= flip ? 1 : 0) : output[i - 1];
                    latch[i].sample(GateOp.NOT.eval(new int[] {in}, new GateOp.State(), t, GateOp.Overflow.SATURATE), 1);
                } else if (latch[i].take() && latch[i].value() != output[i]) {
                    output[i] = latch[i].value();
                    changed[i] = t;
                }
            }
        }
        return changed;
    }

    @Test
    void aChainTakesOneRedstoneTickPerGateInAnyTickOrder() {
        long flip = 101; // sources change on publish ticks
        long[] forward = run(false, flip), reverse = run(true, flip);
        assertArrayEquals(forward, reverse);
        for (int i = 0; i < GATES; i++) assertEquals(flip + 2L * (i + 1), forward[i], "gate " + i);
    }

    @Test
    void everyTickEitherSamplesOrPublishes() {
        for (long t = -4; t < 4; t++) assertTrue(SignalClock.samples(t) != SignalClock.publishes(t));
        assertTrue(SignalClock.samples(0));
    }

    @Test
    void aLatchGivesWhatItSampledOnce() {
        SignalClock.Latch l = new SignalClock.Latch();
        assertFalse(l.take()); // a gate that has only just loaded publishes nothing
        l.sample(7, 3);
        assertTrue(l.take());
        assertEquals(7, l.value());
        assertEquals(3, l.high());
        assertFalse(l.take());
    }
}
