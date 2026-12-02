package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.int16stone.SignalNetwork.Wire;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SignalNetworkTest {
    private static final int RED = 14;
    private static final int BLUE = 11;
    private static final int NONE = SignalNetwork.NONE;

    private final Map<String, List<Wire<String>>> wires = new HashMap<>();

    private void wire(String a, String b, int channel) {
        wires.computeIfAbsent(a, k -> new ArrayList<>()).add(new Wire<>(b, channel));
        wires.computeIfAbsent(b, k -> new ArrayList<>()).add(new Wire<>(a, channel));
    }

    private int[] run(String start, Map<String, Integer> sources) {
        return SignalNetwork.signals(start, n -> wires.getOrDefault(n, List.of()), (n, k) -> sources.getOrDefault(n, NONE));
    }

    @Test
    void negativeOnlyChannel() {
        wire("a", "b", RED);
        int[] s = run("a", Map.of("b", -1234));
        assertEquals(-1234, s[RED]);
        assertEquals(-1234, SignalNetwork.max(s));
    }

    @Test
    void emptyChannelIsNone() {
        wire("a", "b", RED);
        int[] s = run("a", Map.of("b", 5));
        assertEquals(NONE, s[BLUE]);
        assertEquals(NONE, SignalNetwork.max(run("a", Map.of())));
    }

    @Test
    void zeroBeatsNegativeAndNegativeBeatsNone() {
        wire("a", "r", RED);
        wire("b", "r", RED);
        wire("c", "r", BLUE);
        int[] s = run("r", Map.of("a", 0, "b", -5, "c", -5));
        assertEquals(0, s[RED]);
        assertEquals(-5, s[BLUE]);
        assertEquals(NONE, s[0]);
    }

    @Test
    void colouredWireCarriesOnlyItsChannel() {
        wire("a", "b", RED);
        int[] s = run("b", Map.of("a", 7));
        assertEquals(7, s[RED]);
        assertEquals(NONE, s[BLUE]);
    }

    @Test
    void multiAndBigCarryEveryChannel() {
        for (int kind : new int[] {SignalNetwork.MULTI, SignalNetwork.BIG}) {
            wires.clear();
            wire("a", "b", kind);
            for (int v : run("b", Map.of("a", 9))) assertEquals(9, v);
        }
    }

    @Test
    void maxOfTwoSourcesOnOneChannel() {
        wire("a", "r", RED);
        wire("b", "r", RED);
        assertEquals(300, run("r", Map.of("a", 100, "b", 300))[RED]);
    }

    @Test
    void relayChainAndCycle() {
        wire("a", "b", RED);
        wire("b", "c", RED);
        wire("c", "a", RED);
        wire("c", "d", RED);
        assertEquals(42, run("a", Map.of("d", 42))[RED]);
    }

    @Test
    void sourceValueDiffersPerChannel() {
        wire("a", "b", SignalNetwork.MULTI);
        int[] s = SignalNetwork.signals("b", n -> wires.getOrDefault(n, List.of()),
                (n, k) -> n.equals("a") && k == RED ? 7 : n.equals("a") && k == BLUE ? -3 : NONE);
        assertEquals(7, s[RED]);
        assertEquals(-3, s[BLUE]);
        assertEquals(NONE, s[0]);
    }

    @Test
    void shownChannels() {
        int[] s = new int[SignalNetwork.CHANNELS];
        java.util.Arrays.fill(s, NONE);
        s[3] = -5;
        s[9] = 0;
        assertEquals(List.of(RED), SignalNetwork.shownChannels(RED, s));
        assertEquals(List.of(3, 9), SignalNetwork.shownChannels(SignalNetwork.MULTI, s));
        assertEquals(List.of(3, 9), SignalNetwork.shownChannels(SignalNetwork.BIG, s));
        java.util.Arrays.fill(s, NONE);
        assertEquals(List.of(), SignalNetwork.shownChannels(SignalNetwork.BIG, s));
    }

    @Test
    void cacheMatchesStaticSearch() {
        java.util.Random rnd = new java.util.Random(42);
        for (int round = 0; round < 50; round++) {
            wires.clear();
            int n = 2 + rnd.nextInt(12);
            for (int i = 0; i < n * 2; i++) wire("n" + rnd.nextInt(n), "n" + rnd.nextInt(n), rnd.nextInt(SignalNetwork.BIG + 1));
            Map<String, int[]> src = new HashMap<>();
            for (int i = 0; i < n; i++) {
                int[] v = new int[SignalNetwork.CHANNELS];
                for (int k = 0; k < v.length; k++) v[k] = rnd.nextInt(3) == 0 ? rnd.nextInt(7) - 3 : NONE;
                src.put("n" + i, v);
            }
            Map<String, Integer> wireCalls = new HashMap<>();
            Map<String, Integer> sourceCalls = new HashMap<>();
            SignalNetwork.Cache<String> cache = new SignalNetwork.Cache<>(
                    x -> { wireCalls.merge(x, 1, Integer::sum); return wires.getOrDefault(x, List.of()); },
                    x -> { sourceCalls.merge(x, 1, Integer::sum); return src.get(x).clone(); });
            for (int i = 0; i < n; i++) {
                String start = "n" + i;
                int[] with = SignalNetwork.signals(start, x -> wires.getOrDefault(x, List.of()), (x, k) -> src.get(x)[k]);
                int[] without = SignalNetwork.signals(start, x -> wires.getOrDefault(x, List.of()),
                        (x, k) -> x.equals(start) ? NONE : src.get(x)[k]);
                org.junit.jupiter.api.Assertions.assertArrayEquals(with, cache.signals(start, false));
                org.junit.jupiter.api.Assertions.assertArrayEquals(without, cache.signals(start, true));
            }
            wireCalls.values().forEach(c -> assertEquals(1, c));
            sourceCalls.values().forEach(c -> assertEquals(1, c)); // one call gives all channels
        }
    }

    @Test
    void forgetRereadsOneSourceAndOnlyItsNetworks() {
        java.util.Random rnd = new java.util.Random(7);
        for (int round = 0; round < 50; round++) {
            wires.clear();
            int n = 4 + rnd.nextInt(12);
            for (int i = 0; i < n; i++) wire("n" + rnd.nextInt(n), "n" + rnd.nextInt(n), rnd.nextInt(SignalNetwork.BIG + 1));
            wire("far1", "far2", SignalNetwork.MULTI); // a network no change below touches
            Map<String, int[]> src = new HashMap<>();
            for (String node : List.of("far1", "far2")) src.put(node, new int[SignalNetwork.CHANNELS]);
            for (int i = 0; i < n; i++) {
                int[] v = new int[SignalNetwork.CHANNELS];
                for (int k = 0; k < v.length; k++) v[k] = rnd.nextInt(3) == 0 ? rnd.nextInt(7) - 3 : NONE;
                src.put("n" + i, v);
            }
            Map<String, Integer> wireCalls = new HashMap<>();
            Map<String, Integer> sourceCalls = new HashMap<>();
            SignalNetwork.Cache<String> cache = new SignalNetwork.Cache<>(
                    x -> { wireCalls.merge(x, 1, Integer::sum); return wires.getOrDefault(x, List.of()); },
                    x -> { sourceCalls.merge(x, 1, Integer::sum); return src.get(x).clone(); });
            for (String node : src.keySet()) cache.signals(node, true);
            String changed = "n" + rnd.nextInt(n);
            for (int k = 0; k < SignalNetwork.CHANNELS; k++) src.get(changed)[k] = rnd.nextInt(2) == 0 ? rnd.nextInt(99) : NONE;
            cache.forget(changed);
            for (String start : src.keySet()) {
                int[] with = SignalNetwork.signals(start, x -> wires.getOrDefault(x, List.of()), (x, k) -> src.get(x)[k]);
                int[] without = SignalNetwork.signals(start, x -> wires.getOrDefault(x, List.of()),
                        (x, k) -> x.equals(start) ? NONE : src.get(x)[k]);
                org.junit.jupiter.api.Assertions.assertArrayEquals(with, cache.signals(start, false));
                org.junit.jupiter.api.Assertions.assertArrayEquals(without, cache.signals(start, true));
            }
            wireCalls.values().forEach(c -> assertEquals(1, c)); // wires are never read again
            for (Map.Entry<String, Integer> e : sourceCalls.entrySet()) // only the changed node's values are
                assertEquals(e.getKey().equals(changed) ? 2 : 1, e.getValue());
        }
    }

    @Test
    void allChannelNetworksShareOneSearch() {
        // components joined only by multi and big wires (a wall of lamps) are searched once for all channels; with forget
        java.util.Random rnd = new java.util.Random(11);
        for (int round = 0; round < 50; round++) {
            wires.clear();
            int n = 3 + rnd.nextInt(12);
            for (int i = 0; i < n; i++) wire("n" + rnd.nextInt(n), "n" + rnd.nextInt(n), SignalNetwork.MULTI + rnd.nextInt(2));
            if (round % 2 == 0) wire("n0", "x", rnd.nextInt(SignalNetwork.CHANNELS)); // one plain wire spoils n0's network
            Map<String, int[]> src = new HashMap<>();
            for (int i = 0; i < n; i++) {
                int[] v = new int[SignalNetwork.CHANNELS];
                for (int k = 0; k < v.length; k++) v[k] = rnd.nextInt(2) == 0 ? rnd.nextInt(7) - 3 : NONE;
                src.put("n" + i, v);
            }
            src.put("x", new int[SignalNetwork.CHANNELS]);
            Map<String, Integer> wireCalls = new HashMap<>();
            SignalNetwork.Cache<String> cache = new SignalNetwork.Cache<>(
                    x -> { wireCalls.merge(x, 1, Integer::sum); return wires.getOrDefault(x, List.of()); }, x -> src.get(x).clone());
            for (int step = 0; step < 3; step++) {
                for (String start : src.keySet()) {
                    int[] with = SignalNetwork.signals(start, x -> wires.getOrDefault(x, List.of()), (x, k) -> src.get(x)[k]);
                    int[] without = SignalNetwork.signals(start, x -> wires.getOrDefault(x, List.of()),
                            (x, k) -> x.equals(start) ? NONE : src.get(x)[k]);
                    org.junit.jupiter.api.Assertions.assertArrayEquals(with, cache.signals(start, false));
                    org.junit.jupiter.api.Assertions.assertArrayEquals(without, cache.signals(start, true));
                }
                String changed = "n" + rnd.nextInt(n);
                for (int k = 0; k < SignalNetwork.CHANNELS; k++) src.get(changed)[k] = rnd.nextInt(2) == 0 ? rnd.nextInt(99) : NONE;
                cache.forget(changed);
            }
            wireCalls.values().forEach(c -> assertEquals(1, c));
        }
    }

    @Test
    void exactlyOneEndOfAWirePays() {
        // every offset in a small cube, and every pair of different ports for two ends in one block
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) for (int z = -2; z <= 2; z++)
            for (int p = 0; p < 3; p++) for (int q = 0; q < 3; q++) {
                if (x == 0 && y == 0 && z == 0 && p == q) continue; // an end is never wired to itself
                assertNotEquals(SignalNetwork.pays(x, y, z, p, q), SignalNetwork.pays(-x, -y, -z, q, p),
                        x + "," + y + "," + z + " ports " + p + "," + q);
            }
        // the order plain connectors always had: y first, then z, then x
        assertTrue(SignalNetwork.pays(-5, 1, -5, 0, 0));
        assertTrue(SignalNetwork.pays(-5, 0, 1, 0, 0));
        assertTrue(SignalNetwork.pays(1, 0, 0, 0, 0));
    }

    @Test
    void aNewTickReadsSourcesAgainButNotWires() {
        // a - b - c on multi wires, d apart; b and d are sources
        Map<String, List<SignalNetwork.Wire<String>>> wires = new HashMap<>();
        wires.put("a", List.of(new SignalNetwork.Wire<>("b", SignalNetwork.MULTI)));
        wires.put("b", List.of(new SignalNetwork.Wire<>("a", SignalNetwork.MULTI), new SignalNetwork.Wire<>("c", 3)));
        wires.put("c", List.of(new SignalNetwork.Wire<>("b", 3)));
        Map<String, Integer> value = new HashMap<>(Map.of("b", 5, "d", 9));
        Map<String, Integer> wireCalls = new HashMap<>(), sourceCalls = new HashMap<>();
        SignalNetwork.Cache<String> cache = new SignalNetwork.Cache<>(
                x -> { wireCalls.merge(x, 1, Integer::sum); return wires.getOrDefault(x, List.of()); },
                x -> {
                    sourceCalls.merge(x, 1, Integer::sum);
                    int[] out = new int[SignalNetwork.CHANNELS];
                    java.util.Arrays.fill(out, value.getOrDefault(x, SignalNetwork.NONE));
                    return out;
                });
        for (int tick = 0; tick < 3; tick++) {
            for (String n : List.of("a", "b", "c", "d")) {
                int[] expect = SignalNetwork.signals(n, x -> wires.getOrDefault(x, List.of()), (x, k) -> value.getOrDefault(x, SignalNetwork.NONE));
                org.junit.jupiter.api.Assertions.assertArrayEquals(expect, cache.signals(n, false), n + " tick " + tick);
            }
            assertEquals(SignalNetwork.NONE, cache.signals("b", true)[0]); // b never reads itself back
            int t = tick;
            wireCalls.values().forEach(c -> assertEquals(1, c)); // wires only ever once
            sourceCalls.values().forEach(c -> assertEquals(t + 1, c)); // sources once per tick
            value.put("b", 6 + tick); // no forget: the next tick must see it by itself
            cache.nextTick();
        }
    }
}
