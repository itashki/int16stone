package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
