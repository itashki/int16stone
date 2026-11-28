package com.aerostone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SignalNetworkTest {
    private static int run(String start, Map<String, List<String>> links, Map<String, Integer> sources) {
        return SignalNetwork.maxSignal(start, n -> links.getOrDefault(n, List.of()), n -> sources.getOrDefault(n, 0));
    }

    @Test
    void strongestSourceInChainWins() {
        var links = Map.of("a", List.of("b"), "b", List.of("a", "c"), "c", List.of("b"));
        assertEquals(200, run("a", links, Map.of("a", 10, "c", 200)));
    }

    @Test
    void isolatedNodeIgnoresOtherNetworks() {
        assertEquals(0, run("a", Map.of("x", List.of("y")), Map.of("y", 255)));
    }

    @Test
    void cycleTerminates() {
        var links = Map.of("a", List.of("b"), "b", List.of("c"), "c", List.of("a"));
        assertEquals(42, run("a", links, Map.of("c", 42)));
    }

    @Test
    void relayHopCarriesSignalOneWay() {
        // d1 is a dispatcher on a relay whose receiver is u2
        var links = Map.of("u1", List.of("u2"), "u2", List.of("u1"), "d1", List.of("d2", "d3", "u2"),
                "d2", List.of("d1", "d3"), "d3", List.of("d1", "d2"));
        var sources = Map.of("u1", 200, "d3", 250);
        assertEquals(250, run("d2", links, sources));
        assertEquals(200, run("u2", links, sources));
    }
}
