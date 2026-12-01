package com.int16stone;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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

    /**
     * Memoised {@link #signals}: wires and sources are read once per node (a source for all channels in one call), and per channel each connected component is searched once.
     * Assumes wires are symmetric, so every node of a component shares its result.
     */
    public static final class Cache<T> {
        private record Comp<T>(int best, T bestNode, int other, Set<T> nodes) {}

        private final Function<T, ? extends Collection<Wire<T>>> wires;
        private final Function<T, int[]> sources;
        private final Map<T, Collection<Wire<T>>> wireMemo = new HashMap<>();
        private final Map<T, int[]> sourceMemo = new HashMap<>();
        private final List<Map<T, Comp<T>>> comps = new ArrayList<>();

        /** {@code sources} gives a node's value on every channel at once (NONE where it is no source), so a node is looked up once, not per channel. */
        public Cache(Function<T, ? extends Collection<Wire<T>>> wires, Function<T, int[]> sources) {
            this.wires = wires;
            this.sources = sources;
            for (int k = 0; k < CHANNELS; k++) comps.add(new HashMap<>());
        }

        private int sourceAt(T node, int k) {
            return sourceMemo.computeIfAbsent(node, sources)[k];
        }

        private Comp<T> comp(T start, int k) {
            Comp<T> known = comps.get(k).get(start);
            if (known != null) return known;
            Set<T> seen = new HashSet<>();
            ArrayDeque<T> queue = new ArrayDeque<>();
            seen.add(start);
            queue.add(start);
            int best = NONE, other = NONE;
            T bestNode = null;
            while (!queue.isEmpty()) {
                T node = queue.poll();
                int v = sourceAt(node, k);
                if (bestNode == null || v > best) {
                    other = Math.max(other, best);
                    best = v;
                    bestNode = node;
                } else {
                    other = Math.max(other, v);
                }
                for (Wire<T> w : wireMemo.computeIfAbsent(node, n -> new ArrayList<>(wires.apply(n)))) {
                    if ((w.channel() == k || w.channel() >= MULTI) && seen.add(w.to())) queue.add(w.to());
                }
            }
            Comp<T> c = new Comp<>(best, bestNode, other, seen);
            for (T n : seen) comps.get(k).put(n, c);
            return c;
        }

        /**
         * A node's source value changed: forgets that value and, per channel, the result of the component the node is in.
         * Wires and every other component stay, so one changing source does not make unrelated networks search again.
         */
        public void forget(T node) {
            sourceMemo.remove(node);
            for (Map<T, Comp<T>> byNode : comps) {
                Comp<T> c = byNode.get(node);
                if (c != null) for (T n : c.nodes()) byNode.remove(n);
            }
        }

        /** Like {@link #signals}; with {@code excludeStart} the start node counts as no source. */
        public int[] signals(T start, boolean excludeStart) {
            int[] out = new int[CHANNELS];
            for (int k = 0; k < CHANNELS; k++) {
                Comp<T> c = comp(start, k);
                out[k] = excludeStart && start.equals(c.bestNode()) ? c.other() : c.best();
            }
            return out;
        }
    }

    /**
     * Whether this end of a wire is the one a schematic charges the coil to; of a wire's two ends exactly one is.
     * {@code (dx, dy, dz)} is the far end's block offset: the end looking at the greater block pays (y, then z, then x),
     * and for two ends in one block the one whose far end has the greater index.
     */
    public static boolean pays(int dx, int dy, int dz, int port, int farPort) {
        int c = dy != 0 ? dy : dz != 0 ? dz : dx;
        return c > 0 || c == 0 && farPort > port;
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
