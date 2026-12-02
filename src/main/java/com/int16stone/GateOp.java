package com.int16stone;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** The signal gate operations. Pure logic with no Minecraft types; see docs/plans/signal-gates.md. */
public enum GateOp {
    ADD("A", "B"), SUBTRACT("A", "B"), MULTIPLY("A", "B"), DIVIDE("A", "B"), MODULO("A", "B"),
    AND("A", "B"), OR("A", "B"), XOR("A", "B"), NOT("A"), NOR("A", "B"), NAND("A", "B"), EQUAL("A", "B"),
    IMPLIES("A", "B"), GREATER("A", "B"), GREATER_EQUAL("A", "B"), LESS("A", "B"), LESS_EQUAL("A", "B"), NOT_EQUAL("A", "B"),
    BIT_AND("A", "B"), BIT_OR("A", "B"), BIT_XOR("A", "B"), BIT_NOT("A"), SHIFT_LEFT("A", "B"), SHIFT_RIGHT("A", "B"),
    SR_LATCH("S", "R"), D_FLIP_FLOP("D", "Clock"), T_FLIP_FLOP("T"), TIMER("Length", "Period"), RANDOM();

    public enum Overflow { SATURATE, WRAP }

    /** Flip-flop memory: the output {@code q} and whether the edge input was truthy last time. */
    public static final class State {
        public int q;
        public boolean prev;
        /** The RANDOM gate's output range. */
        public int lo = SignalNetwork.MIN_SIGNAL, hi = SignalNetwork.MAX_SIGNAL;
    }

    private static final int NONE = SignalNetwork.NONE;
    private final String[] ports;

    GateOp(String... ports) { this.ports = ports; }

    public String id() { return "signal_" + name().toLowerCase(Locale.ROOT); }
    public int inputs() { return ports.length; }
    public String port(int i) { return ports[i]; }

    private static boolean truthy(int v) { return v != 0; }

    private static int fit(int v, Overflow mode) {
        return mode == Overflow.WRAP ? (short) v : Math.max(SignalNetwork.MIN_SIGNAL, Math.min(SignalNetwork.MAX_SIGNAL, v));
    }

    /** True when this gate explodes: DIVIDE or MODULO with a real 0 (not NONE) on port B. */
    public boolean explodes(int[] in) {
        return (this == DIVIDE || this == MODULO) && in[1] == 0;
    }

    /**
     * Evaluates one gate. {@code in} holds one value per input (NONE allowed; for TIMER the caller has already
     * replaced NONE). Returns the output, NONE for no signal. {@code st} is only touched by flip-flops.
     */
    public int eval(int[] in, State st, long time, Overflow mode) {
        if (this == RANDOM) return ThreadLocalRandom.current().nextInt(Math.min(st.lo, st.hi), Math.max(st.lo, st.hi) + 1);
        boolean any = false;
        for (int v : in) any |= v != NONE;
        if (this != TIMER && !any) return NONE;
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
                else if (truthy(a)) st.q = 1;
                yield st.q;
            }
            case D_FLIP_FLOP -> {
                if (truthy(b) && !st.prev) st.q = a;
                st.prev = truthy(b);
                yield st.q;
            }
            case T_FLIP_FLOP -> {
                if (truthy(a) && !st.prev) st.q = 1 - st.q;
                st.prev = truthy(a);
                yield st.q;
            }
            case RANDOM -> throw new IllegalStateException(); // handled above
            case TIMER -> {
                int[] w = timerWindow(a, b);
                yield time % w[1] < w[0] ? 1 : 0;
            }
        };
    }

    /** The timer's effective {@code {on ticks, period}}: always off is {0, 1}, always on {1, 1}, else clamped to a period of 4+ and an on part of 2..period-2. */
    public static int[] timerWindow(int length, int period) {
        if (period <= 0 || length <= 0) return new int[] {0, 1};
        if (length >= period) return new int[] {1, 1};
        period = Math.max(period, 4);
        return new int[] {Math.max(2, Math.min(length, period - 2)), period};
    }
}
