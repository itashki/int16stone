package com.aerostone;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** A network carries the strongest source reachable over wires (redstone-like max wins, no loss over distance). */
public final class SignalNetwork {
    public static final int MAX_SIGNAL = 256;

    private SignalNetwork() {}

    public static <T> int maxSignal(T start, Function<T, ? extends Collection<T>> links, ToIntFunction<T> source) {
        Set<T> seen = new HashSet<>();
        ArrayDeque<T> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        int max = 0;
        while (!queue.isEmpty()) {
            T node = queue.poll();
            max = Math.max(max, source.applyAsInt(node));
            for (T next : links.apply(node)) {
                if (seen.add(next)) queue.add(next);
            }
        }
        return max;
    }
}
