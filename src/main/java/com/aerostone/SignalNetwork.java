package com.aerostone;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * A network carries the strongest source reachable over wires of one channel (redstone-like max wins, no loss over distance).
 * A multi wire carries every channel, and a search, or a relay hop, reads every channel where it lands.
 */
public final class SignalNetwork {
    public static final int MAX_SIGNAL = 255;
    public static final int CHANNELS = 16;
    /** A wire that carries every channel. */
    public static final int MULTI = CHANNELS;
    /** A one-way relay hop whose far end is read on every channel. */
    public static final int ANY = -1;
    /** A one-way relay hop that keeps the channel being searched (ANY stays ANY). */
    public static final int SAME = -2;

    private SignalNetwork() {}

    public record Wire<T>(T to, int channel) {}

    private record At<T>(T node, int channel) {}

    public static <T> int maxSignal(T start, Function<T, ? extends Collection<Wire<T>>> wires, ToIntFunction<T> source) {
        Set<At<T>> seen = new HashSet<>();
        ArrayDeque<At<T>> queue = new ArrayDeque<>();
        At<T> first = new At<>(start, ANY);
        seen.add(first);
        queue.add(first);
        int max = 0;
        while (!queue.isEmpty()) {
            At<T> at = queue.poll();
            max = Math.max(max, source.applyAsInt(at.node()));
            for (Wire<T> w : wires.apply(at.node())) {
                if (w.channel() == ANY) {
                    visit(seen, queue, w.to(), ANY);
                } else if (w.channel() == SAME) {
                    visit(seen, queue, w.to(), at.channel());
                } else if (at.channel() == ANY) {
                    if (w.channel() == MULTI) for (int k = 0; k < CHANNELS; k++) visit(seen, queue, w.to(), k);
                    else visit(seen, queue, w.to(), w.channel());
                } else if (w.channel() == at.channel() || w.channel() == MULTI) {
                    visit(seen, queue, w.to(), at.channel());
                }
            }
        }
        return max;
    }

    private static <T> void visit(Set<At<T>> seen, ArrayDeque<At<T>> queue, T node, int channel) {
        At<T> next = new At<>(node, channel);
        if (seen.add(next)) queue.add(next);
    }
}
