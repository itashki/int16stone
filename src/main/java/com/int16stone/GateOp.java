package com.int16stone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** The signal gate operations. Pure logic with no Minecraft types; see docs/plans/signal-gates.md. */
public enum GateOp {
    ADD("A", "B"), SUBTRACT("A", "B"), MULTIPLY("A", "B"), DIVIDE("A", "B"), MODULO("A", "B"),
    AND("A", "B"), OR("A", "B"), XOR("A", "B"), NOT("A"), NOR("A", "B"), NAND("A", "B"), EQUAL("A", "B"),
    IMPLIES("A", "B"), GREATER("A", "B"), GREATER_EQUAL("A", "B"), LESS("A", "B"), LESS_EQUAL("A", "B"), NOT_EQUAL("A", "B"),
    BIT_AND("A", "B"), BIT_OR("A", "B"), BIT_XOR("A", "B"), BIT_NOT("A"), SHIFT_LEFT("A", "B"), SHIFT_RIGHT("A", "B"),
    SR_LATCH("S", "R"), D_FLIP_FLOP("D", "Clock"), T_FLIP_FLOP("T"), TIMER("Length", "Period", "Strength"), RANDOM("Min", "Max"), DELAY("A", "Delay"),
    BIT_SPLIT("A", "High"), BIT_MERGE("A");

    public enum Overflow { SATURATE, WRAP }

    /** The longest timer length, timer period and delay, in ticks. */
    public static final int MAX_TIMER = Short.MAX_VALUE;
    /** How many input changes a DELAY remembers; past that the oldest is dropped, so its output skips ahead. */
    public static final int MAX_LINE = 1024;

    /** A gate's memory: a flip-flop's output {@code q} (NONE until it first stores something) and whether its edge input was truthy last time, and a DELAY's line. */
    public static final class State {
        public int q = SignalNetwork.NONE;
        public boolean prev;
        /** A DELAY's input history: {game time, value} per change, oldest first. */
        final List<long[]> line = new ArrayList<>();
        /** Counts the changes to {@link #line}, so a caller can tell that the memory needs saving. */
        public int rev;

        public long[] lineTimes() { return line.stream().mapToLong(e -> e[0]).toArray(); }
        public int[] lineValues() { return line.stream().mapToInt(e -> (int) e[1]).toArray(); }

        /** Restores a saved line; values are brought into range and anything past a time that goes backwards is dropped. */
        public void setLine(long[] times, int[] values) {
            line.clear();
            for (int i = 0; i < Math.min(Math.min(times.length, values.length), MAX_LINE); i++) {
                if (i > 0 && times[i] < times[i - 1]) break;
                line.add(new long[] {times[i], values[i] == NONE ? NONE : fit(values[i], Overflow.SATURATE)});
            }
        }
    }

    private static final int NONE = SignalNetwork.NONE;
    private final String[] ports;

    GateOp(String... ports) { this.ports = ports; }

    public String id() { return "signal_" + name().toLowerCase(Locale.ROOT); }
    public int inputs() { return ports.length; }
    public String port(int i) { return ports[i]; }

    /**
     * What each input reads while nothing is wired to it, NONE for an input without such a setting. A wired input that
     * carries a signal overrides its setting.
     */
    public int[] defaults() {
        int[] d = new int[ports.length];
        Arrays.fill(d, NONE);
        switch (this) {
            case TIMER -> { d[0] = 10; d[1] = 20; d[2] = 1; }
            case RANDOM -> { d[0] = SignalNetwork.MIN_SIGNAL; d[1] = SignalNetwork.MAX_SIGNAL; }
            case DELAY -> d[1] = 20;
            case BIT_SPLIT -> d[1] = 1;
            default -> { }
        }
        return d;
    }

    public boolean hasSetting(int port) { return port >= 0 && port < ports.length && defaults()[port] != NONE; }

    /** True when the setting of {@code port} is a signal value (may be negative), false when it counts ticks. */
    public boolean signed(int port) { return this == RANDOM || (this == TIMER && port == 2) || (this == BIT_SPLIT && port == 1); }

    /** True for the Bit Splitter: its output differs per channel (see {@link #bit}), which a circuit node cannot carry. */
    public boolean splits() { return this == BIT_SPLIT; }

    /** True for the Bit Merger: its input reads all 16 channels at once (see {@link #merge}), which a circuit node cannot carry. */
    public boolean merges() { return this == BIT_MERGE; }

    /** Whether a Signal Circuit may hold this op as a node. */
    public boolean inCircuit() { return !splits() && !merges(); }

    /** The Bit Splitter's output on channel {@code bit} for input {@code value}: {@code high} when that bit is set, else 0; no signal for no signal. */
    public static int bit(int value, int bit, int high) {
        return value == NONE ? NONE : (value >> bit & 1) != 0 ? high : 0;
    }

    /** The Bit Merger's value for the 16 channels {@code signals}: bit k is set when channel k carries a nonzero signal; no signal when no channel has one. */
    public static int merge(int[] signals) {
        if (signals == null) return NONE;
        int v = 0;
        boolean any = false;
        for (int k = 0; k < Math.min(16, signals.length); k++) {
            any |= signals[k] != NONE;
            if (signals[k] != NONE && signals[k] != 0) v |= 1 << k;
        }
        return any ? (short) v : NONE; // bit 15 is the sign bit
    }

    public int clampSetting(int port, int v) {
        return signed(port) ? fit(v, Overflow.SATURATE) : Math.max(0, Math.min(MAX_TIMER, v));
    }

    /** Replaces every input without a signal by its setting, in place. */
    public void fill(int[] in, int[] settings) {
        for (int i = 0; i < in.length; i++) if (in[i] == NONE && i < settings.length) in[i] = settings[i];
    }

    /**
     * What input {@code port} reads: from {@code signals} (null for none) the value on {@code channel}, or the biggest
     * one for -1, and its setting while that is no signal. The Bit Merger's input packs all channels (see {@link #merge}).
     */
    public int read(int port, int[] signals, int channel, int[] settings) {
        if (merges()) return merge(signals);
        int v = signals == null ? NONE : channel < 0 ? SignalNetwork.max(signals) : signals[channel];
        return v == NONE && port < settings.length ? settings[port] : v;
    }

    /** True for the flip-flops: they keep emitting what they store even while no input has a signal. */
    public boolean remembers() { return this == SR_LATCH || this == D_FLIP_FLOP || this == T_FLIP_FLOP; }

    private static boolean truthy(int v) { return v != 0; }

    private static int fit(int v, Overflow mode) {
        return mode == Overflow.WRAP ? (short) v : Math.max(SignalNetwork.MIN_SIGNAL, Math.min(SignalNetwork.MAX_SIGNAL, v));
    }

    /** True when this gate explodes: DIVIDE or MODULO with a real 0 (not NONE) on port B. */
    public boolean explodes(int[] in) {
        return (this == DIVIDE || this == MODULO) && in[1] == 0;
    }

    /**
     * Evaluates one gate. {@code in} holds one value per input (NONE allowed; the caller has already put the settings
     * in with {@link #fill}). Returns the output, NONE for no signal. {@code st} is only touched by flip-flops and DELAY.
     */
    public int eval(int[] in, State st, long time, Overflow mode) {
        if (this == RANDOM) {
            int lo = in[0] == NONE ? SignalNetwork.MIN_SIGNAL : in[0], hi = in[1] == NONE ? SignalNetwork.MAX_SIGNAL : in[1];
            return ThreadLocalRandom.current().nextInt(Math.min(lo, hi), Math.max(lo, hi) + 1);
        }
        if (this == DELAY) return delay(st, in[0], in[1] == NONE ? 0 : in[1], time); // no signal is delayed like any value
        boolean any = false;
        for (int v : in) any |= v != NONE;
        if (this != TIMER && !any && !remembers()) return NONE;
        int a = in[0] == NONE ? 0 : in[0];
        int b = in.length > 1 && in[1] != NONE ? in[1] : 0;
        return switch (this) {
            case ADD -> fit(a + b, mode);
            case SUBTRACT -> fit(a - b, mode);
            case MULTIPLY -> fit(a * b, mode);
            case DIVIDE -> b == 0 ? NONE : fit(a / b, mode);
            case MODULO -> b == 0 ? NONE : a % b;
            case AND -> truthy(a) ? b : a;
            case OR -> truthy(a) ? a : b;
            case XOR -> truthy(a) == truthy(b) ? 0 : truthy(a) ? a : b;
            case NOT -> truthy(a) ? 0 : 1;
            case NOR -> truthy(a) || truthy(b) ? 0 : 1;
            case NAND -> truthy(a) && truthy(b) ? 0 : 1;
            case EQUAL -> a == b ? 1 : 0;
            case IMPLIES -> truthy(a) ? b : 1;
            case GREATER -> a > b ? 1 : 0;
            case GREATER_EQUAL -> a >= b ? 1 : 0;
            case LESS -> a < b ? 1 : 0;
            case LESS_EQUAL -> a <= b ? 1 : 0;
            case NOT_EQUAL -> a != b ? 1 : 0;
            case BIT_AND -> a & b;
            case BIT_OR -> a | b;
            case BIT_XOR -> a ^ b;
            case BIT_NOT -> ~a;
            case SHIFT_LEFT -> fit(a << Math.max(0, Math.min(16, b)), mode);
            case SHIFT_RIGHT -> a >> Math.max(0, Math.min(16, b));
            case SR_LATCH -> {
                if (truthy(b)) st.q = 0;
                else if (truthy(a)) st.q = a;
                yield st.q;
            }
            case D_FLIP_FLOP -> {
                if (truthy(b) && !st.prev) st.q = a;
                st.prev = truthy(b);
                yield st.q;
            }
            case T_FLIP_FLOP -> {
                if (truthy(a) && !st.prev) st.q = st.q != NONE && truthy(st.q) ? 0 : a;
                st.prev = truthy(a);
                yield st.q;
            }
            case RANDOM, DELAY -> throw new IllegalStateException(); // handled above
            case BIT_SPLIT -> in[0] == NONE ? NONE : a; // the value to split; the caller spreads it with bit()
            case BIT_MERGE -> a; // read() already packed the channels
            case TIMER -> {
                int[] w = timerWindow(a, b);
                yield time % w[1] < w[0] ? (in.length > 2 && in[2] != NONE ? in[2] : 1) : 0;
            }
        };
    }

    /**
     * The DELAY gate: what the input was {@code ticks} game ticks ago (NONE before its history starts). It records the
     * input by game time, so it may run any number of times in a tick; the last value of a tick is the one kept.
     */
    static int delay(State st, int v, int ticks, long time) {
        long then = time - Math.max(0, Math.min(MAX_TIMER, ticks));
        List<long[]> q = st.line;
        if (!q.isEmpty() && q.get(q.size() - 1)[0] > time) { // the clock went back (a copy from another world)
            q.clear();
            st.rev++;
        }
        long[] last = q.isEmpty() ? null : q.get(q.size() - 1);
        if (last == null || last[1] != v) {
            if (last != null && last[0] == time) last[1] = v;
            else q.add(new long[] {time, v});
            st.rev++;
        }
        // only the newest change at or before `then` and those after it matter
        while (q.size() > MAX_LINE || (q.size() > 1 && q.get(1)[0] <= then)) {
            q.remove(0);
            st.rev++;
        }
        return q.get(0)[0] <= then ? (int) q.get(0)[1] : NONE;
    }

    /** The timer's effective {@code {on ticks, period}}: always off is {0, 1}, always on {1, 1}, else clamped to a period of 4+ and an on part of 2..period-2. */
    public static int[] timerWindow(int length, int period) {
        if (period <= 0 || length <= 0) return new int[] {0, 1};
        if (length >= period) return new int[] {1, 1};
        period = Math.max(period, 4);
        return new int[] {Math.max(2, Math.min(length, period - 2)), period};
    }
}
