package com.int16stone;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
     * Memoised {@link #signals}: wires are read once per node and kept until the cache is thrown away, sources are read
     * once per node and tick (all channels in one call), and per channel each connected component is searched once.
     * Assumes wires are symmetric, so every node of a component shares its result. {@link #nextTick} keeps the wires and
     * the components and only forgets the source values, so a network that does not change costs one source read per
     * node and tick, not a new search.
     */
    public static final class Cache<T> {
        /** The nodes of one component in search order (a tie goes to the first), and their source values as of {@code stamp}. */
        private static final class Group<T> {
            final List<T> nodes;
            final int[][] src;
            int stamp = -1;
            Comp<T>[] all; // its component on every channel, when only all-channel wires join it

            Group(Collection<T> nodes) {
                this.nodes = new ArrayList<>(nodes);
                src = new int[nodes.size()][];
            }
        }

        /** A component's result on one channel as of {@code stamp}: the biggest source, its node, and the biggest of the rest. */
        private static final class Comp<T> {
            final Group<T> group;
            int best, other, stamp = -1;
            T bestNode;

            Comp(Group<T> group) {
                this.group = group;
            }
        }

        private final Function<T, ? extends Collection<Wire<T>>> wires;
        private final Function<T, int[]> sources;
        private final Map<T, Collection<Wire<T>>> wireMemo = new HashMap<>();
        private final Map<T, int[]> sourceMemo = new HashMap<>();
        // per node, its component on each channel (null: not searched yet); the nodes of a component joined only by
        // all-channel wires share one array, so a big wall of lamps costs one entry per node, not sixteen
        private final Map<T, Comp<T>[]> comps = new HashMap<>();
        private int tick;

        /** {@code sources} gives a node's value on every channel at once (NONE where it is no source), so a node is looked up once, not per channel. */
        public Cache(Function<T, ? extends Collection<Wire<T>>> wires, Function<T, int[]> sources) {
            this.wires = wires;
            this.sources = sources;
        }

        /** A new tick: every source is read again when next asked for; the wires and the components stay. */
        public void nextTick() {
            tick++;
            sourceMemo.clear();
        }

        private Comp<T> search(T start, int k) {
            Set<T> seen = new LinkedHashSet<>(); // in search order, so a tie goes to the same node as before
            ArrayDeque<T> queue = new ArrayDeque<>();
            seen.add(start);
            queue.add(start);
            boolean allChannels = true; // only all-channel wires: every channel has this same component
            while (!queue.isEmpty()) {
                T node = queue.poll();
                for (Wire<T> w : wires(node)) {
                    boolean all = w.channel() >= MULTI;
                    if ((w.channel() == k || all) && seen.add(w.to())) queue.add(w.to());
                    allChannels &= all;
                }
            }
            Group<T> group = new Group<>(seen);
            if (allChannels) {
                Comp<T>[] all = newComps();
                for (int ch = 0; ch < CHANNELS; ch++) all[ch] = new Comp<>(group);
                group.all = all;
                for (T n : seen) comps.put(n, all);
                return all[k];
            }
            Comp<T> c = new Comp<>(group);
            for (T n : seen) comps.computeIfAbsent(n, x -> newComps())[k] = c;
            return c;
        }

        @SuppressWarnings("unchecked")
        private static <T> Comp<T>[] newComps() {
            return (Comp<T>[]) new Comp<?>[CHANNELS];
        }

        /** Brings {@code c} up to this tick: the biggest source on channel {@code k} among its nodes (the first one on a tie) and the biggest of the rest. */
        private void refresh(Comp<T> c, int k) {
            Group<T> g = c.group;
            if (g.stamp != tick) {
                for (int i = 0; i < g.src.length; i++) g.src[i] = sourceMemo.computeIfAbsent(g.nodes.get(i), sources);
                g.stamp = tick;
            }
            if (g.all != null) { // one pass over the nodes settles all sixteen channels
                refreshAll(g);
                return;
            }
            int best = NONE, other = NONE, at = -1;
            for (int i = 0; i < g.src.length; i++) {
                int v = g.src[i][k];
                if (at < 0 || v > best) {
                    other = Math.max(other, best);
                    best = v;
                    at = i;
                } else {
                    other = Math.max(other, v);
                }
            }
            c.best = best;
            c.other = other;
            c.bestNode = g.nodes.get(at);
            c.stamp = tick;
        }

        private void refreshAll(Group<T> g) {
            int[] best = new int[CHANNELS], other = new int[CHANNELS], at = new int[CHANNELS];
            java.util.Arrays.fill(best, NONE);
            java.util.Arrays.fill(other, NONE);
            for (int i = 0; i < g.src.length; i++) {
                int[] v = g.src[i];
                for (int k = 0; k < CHANNELS; k++) {
                    if (i == 0 || v[k] > best[k]) {
                        other[k] = Math.max(other[k], best[k]);
                        best[k] = v[k];
                        at[k] = i;
                    } else {
                        other[k] = Math.max(other[k], v[k]);
                    }
                }
            }
            for (int k = 0; k < CHANNELS; k++) {
                Comp<T> c = g.all[k];
                c.best = best[k];
                c.other = other[k];
                c.bestNode = g.nodes.get(at[k]);
                c.stamp = tick;
            }
        }

        /**
         * A node's source value changed: forgets that value and, per channel, the result of the component the node is in.
         * Wires and every other component stay, so one changing source does not make unrelated networks search again.
         */
        public void forget(T node) {
            sourceMemo.remove(node);
            Comp<T>[] mine = comps.get(node);
            if (mine == null) return;
            for (Comp<T> c : mine) {
                if (c == null) continue;
                c.stamp = -1;
                c.group.stamp = -1;
            }
        }

        /** Where one node's components are, kept by whoever asks for that node every tick so the cache need not look them up again. */
        public static final class Ref<T> {
            private Cache<T> owner;
            private Comp<T>[] comps;
        }

        /** The wires at {@code node}, as the searches read them. */
        public Collection<Wire<T>> wires(T node) {
            return wireMemo.computeIfAbsent(node, n -> new ArrayList<>(wires.apply(n)));
        }

        /** Like {@link #signals}; with {@code excludeStart} the start node counts as no source. */
        public int[] signals(T start, boolean excludeStart) {
            return signals(start, excludeStart, null);
        }

        /** {@link #signals(Object, boolean)} for a caller that keeps a {@code ref} for {@code start} (and for nothing else). */
        public int[] signals(T start, boolean excludeStart, Ref<T> ref) {
            int[] out = new int[CHANNELS];
            // one lookup for all channels while they are known, and none for a ref this cache has filled
            Comp<T>[] known = ref != null && ref.owner == this && ref.comps != null ? ref.comps : comps.get(start);
            for (int k = 0; k < CHANNELS; k++) {
                Comp<T> c = known != null ? known[k] : null;
                if (c == null) {
                    c = search(start, k);
                    known = comps.get(start);
                }
                if (c.stamp != tick) refresh(c, k);
                out[k] = excludeStart && start.equals(c.bestNode) ? c.other : c.best;
            }
            if (ref != null) {
                ref.owner = this;
                ref.comps = known;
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
