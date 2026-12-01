package com.int16stone;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * A network carries, per channel, the biggest int16 source reachable over wires of that channel (no loss over distance).
 * A multi or big wire carries every channel. NONE means no signal and loses to every real value.
 */
public final class SignalNetwork {
    public static final int NONE = Integer.MIN_VALUE;
    public static final int MIN_SIGNAL = Short.MIN_VALUE;
    public static final int MAX_SIGNAL = Short.MAX_VALUE;
    public static final int CHANNELS = 16;
    /** A wire that carries every channel. */
    public static final int MULTI = CHANNELS;
    /** A long wire that carries every channel. */
    public static final int BIG = CHANNELS + 1;

    private SignalNetwork() {}

    public record Wire<T>(T to, int channel) {}

    /** A node's value on one channel; NONE if it is no source there. */
    @FunctionalInterface
    public interface Source<T> {
        int at(T node, int channel);
    }

    /** Per channel, the max of {@code source} on that channel (NONE for a non-source) over the nodes reachable from {@code start}; NONE if none. */
    public static <T> int[] signals(T start, Function<T, ? extends Collection<Wire<T>>> wires, Source<T> source) {
        int[] out = new int[CHANNELS];
        for (int k = 0; k < CHANNELS; k++) {
            int max = NONE;
            Set<T> seen = new HashSet<>();
            ArrayDeque<T> queue = new ArrayDeque<>();
            seen.add(start);
            queue.add(start);
            while (!queue.isEmpty()) {
                T node = queue.poll();
                max = Math.max(max, source.at(node, k));
                for (Wire<T> w : wires.apply(node)) {
                    if ((w.channel() == k || w.channel() >= MULTI) && seen.add(w.to())) queue.add(w.to());
                }
            }
            out[k] = max;
        }
        return out;
    }

    /** The largest entry, or NONE if every entry is NONE. */
    public static int max(int[] signals) {
        int max = NONE;
        for (int s : signals) max = Math.max(max, s);
        return max;
    }

    /** The channels a reading of a wire shows: a colour wire its own channel, multi and big every channel with a signal. */
    public static List<Integer> shownChannels(int wireChannel, int[] signals) {
        List<Integer> out = new ArrayList<>();
        if (wireChannel < MULTI) {
            out.add(wireChannel);
            return out;
        }
        for (int k = 0; k < signals.length; k++) if (signals[k] != NONE) out.add(k);
        return out;
    }
}
