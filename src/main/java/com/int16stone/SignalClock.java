package com.int16stone;

/**
 * When a device that turns signals into signals acts. Gates, Signal Circuits, the Block Encoder and the card devices
 * read their inputs on even game ticks and show a new output on odd ones, so within one tick nothing is both read and
 * changed: the result does not depend on the order block entities tick in, a change never calls into the next device
 * (a chain of any length nests nothing), and every device adds one redstone tick. Pure logic, unit-tested.
 */
public final class SignalClock {
    private SignalClock() {}

    /** Whether inputs are read at this game time. */
    public static boolean samples(long time) {
        return (time & 1) == 0;
    }

    /** Whether outputs change at this game time. */
    public static boolean publishes(long time) {
        return !samples(time);
    }

    /** What a gate worked out on its last sample tick, waiting for the publish tick: its output and a Bit Splitter's High. */
    public static final class Latch {
        private int value, high;
        private boolean full;

        public void sample(int value, int high) {
            this.value = value;
            this.high = high;
            full = true;
        }

        /** Whether something was sampled since the last take; a gate that has only just loaded publishes nothing. */
        public boolean take() {
            boolean was = full;
            full = false;
            return was;
        }

        public int value() {
            return value;
        }

        public int high() {
            return high;
        }
    }
}
