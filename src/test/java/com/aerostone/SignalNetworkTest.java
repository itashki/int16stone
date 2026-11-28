package com.aerostone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.aerostone.SignalNetwork.Wire;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SignalNetworkTest {
    private static final int RED = 14;
    private static final int BLUE = 11;

    private final Map<String, List<Wire<String>>> wires = new HashMap<>();

    private void oneWay(String a, String b, int channel) {
        wires.computeIfAbsent(a, k -> new ArrayList<>()).add(new Wire<>(b, channel));
    }

    private void wire(String a, String b, int channel) {
        oneWay(a, b, channel);
        oneWay(b, a, channel);
    }

    private int run(String start, Map<String, Integer> sources) {
        return SignalNetwork.maxSignal(start, n -> wires.getOrDefault(n, List.of()), n -> sources.getOrDefault(n, 0));
    }

    @Test
    void strongestSourceInChainWins() {
        wire("a", "b", RED);
        wire("b", "c", RED);
        assertEquals(200, run("a", Map.of("a", 10, "c", 200)));
    }

    @Test
    void isolatedNodeIgnoresOtherNetworks() {
        wire("x", "y", RED);
        assertEquals(0, run("a", Map.of("y", 255)));
    }

    @Test
    void cycleTerminates() {
        wire("a", "b", RED);
        wire("b", "c", RED);
        wire("c", "a", RED);
        assertEquals(42, run("a", Map.of("c", 42)));
    }

    @Test
    void relayHopCarriesSignalOneWay() {
        // d1 is a dispatcher on a relay whose receiver is u2
        wire("u1", "u2", RED);
        wire("d1", "d2", RED);
        wire("d1", "d3", RED);
        wire("d2", "d3", RED);
        oneWay("d1", "u2", SignalNetwork.ANY);
        var sources = Map.of("u1", 200, "d3", 250);
        assertEquals(250, run("d2", sources));
        assertEquals(200, run("u2", sources));
    }

    @Test
    void channelsStaySeparate() {
        wire("d1", "r", RED);
        wire("d2", "r", BLUE);
        wire("r", "x", RED);
        wire("r", "y", BLUE);
        var sources = Map.of("d1", 100, "d2", 200);
        assertEquals(100, run("x", sources));
        assertEquals(200, run("y", sources));
    }

    @Test
    void sameChannelTakesTheHighest() {
        wire("d1", "r", RED);
        wire("d3", "r", RED);
        wire("r", "x", RED);
        assertEquals(250, run("x", Map.of("d1", 100, "d3", 250)));
    }

    @Test
    void multiWireCarriesEveryChannel() {
        wire("d1", "r1", RED);
        wire("d2", "r1", BLUE);
        wire("r1", "r2", SignalNetwork.MULTI);
        wire("r2", "x", RED);
        wire("r2", "y", BLUE);
        var sources = Map.of("d1", 100, "d2", 200);
        assertEquals(100, run("x", sources));
        assertEquals(200, run("y", sources));
    }

    @Test
    void hopReadsTheReceiverOnEveryChannel() {
        wire("e", "u", BLUE);
        oneWay("d", "u", SignalNetwork.ANY);
        wire("d", "x", RED);
        assertEquals(150, run("x", Map.of("e", 150)));
    }

    @Test
    void startOnMultiWireReadsEveryChannel() {
        wire("x", "r", SignalNetwork.MULTI);
        wire("r", "d1", RED);
        wire("r", "d2", BLUE);
        assertEquals(200, run("x", Map.of("d1", 100, "d2", 200)));
    }

    @Test
    void multiDispatcherFeedsEveryChannelPastRelay() {
        wire("d", "r", SignalNetwork.MULTI);
        wire("r", "x", RED);
        wire("r", "y", BLUE);
        var sources = Map.of("d", 90);
        assertEquals(90, run("x", sources));
        assertEquals(90, run("y", sources));
    }

    @Test
    void sameHopKeepsChannelsApart() {
        // two dispatchers feed r by colour; r's multi bus reaches u; hop d -> u keeps the channel
        wire("d1", "r", RED);
        wire("d2", "r", BLUE);
        wire("r", "u", SignalNetwork.MULTI);
        oneWay("d", "u", SignalNetwork.SAME);
        wire("d", "q", SignalNetwork.MULTI);
        wire("q", "x", RED);
        wire("q", "y", BLUE);
        var sources = Map.of("d1", 100, "d2", 200);
        assertEquals(100, run("x", sources));
        assertEquals(200, run("y", sources));
    }

    @Test
    void anyHopStillGivesTheStrongestOnEveryChannel() {
        wire("d1", "r", RED);
        wire("d2", "r", BLUE);
        wire("r", "u", SignalNetwork.MULTI);
        oneWay("d", "u", SignalNetwork.ANY);
        wire("d", "q", SignalNetwork.MULTI);
        wire("q", "x", RED);
        wire("q", "y", BLUE);
        var sources = Map.of("d1", 100, "d2", 200);
        assertEquals(200, run("x", sources));
        assertEquals(200, run("y", sources));
    }
}
