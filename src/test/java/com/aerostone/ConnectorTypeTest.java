package com.aerostone;

import static com.aerostone.ConnectorType.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConnectorTypeTest {
    @Test
    void relayTakesManyDispatchers() {
        assertTrue(RELAY.accepts(DISPATCHER, 3, false, false));
    }

    @Test
    void relayWithDispatcherStillTakesOthers() {
        assertTrue(RELAY.accepts(RELAY, 1, false, false));
        assertTrue(RELAY.accepts(RECEIVER, 1, false, false));
    }

    @Test
    void receiverTakesOneWireFromRelayOrDispatcher() {
        assertTrue(RECEIVER.accepts(RELAY, 0, false, false));
        assertTrue(RECEIVER.accepts(DISPATCHER, 0, false, false));
        assertFalse(RECEIVER.accepts(RELAY, 1, false, false));
        assertFalse(RECEIVER.accepts(DISPATCHER, 1, false, false));
    }

    @Test
    void receiversNeverWireToReceivers() {
        assertFalse(RECEIVER.accepts(RECEIVER, 0, false, false));
    }

    @Test
    void dispatcherHasNoLimitOfItsOwn() {
        for (ConnectorType t : values()) assertEquals(t != BIG, DISPATCHER.accepts(t, 5, false, false));
    }

    @Test
    void multiCoilJoinsWhatColouredCoilJoins() {
        for (int wires : new int[] {0, 1}) {
            for (ConnectorType a : values()) {
                for (ConnectorType b : values()) {
                    assertEquals(a.accepts(b, wires, false, false), a.accepts(b, wires, true, false));
                }
            }
        }
        assertTrue(DISPATCHER.accepts(RECEIVER, 0, true, false));
        assertTrue(RELAY.accepts(DISPATCHER, 0, true, false));
    }

    @Test
    void bigCoilJoinsBigToBigOnly() {
        for (int wires : new int[] {0, 5}) {
            for (ConnectorType a : values()) {
                for (ConnectorType b : values()) {
                    assertEquals(a == BIG && b == BIG, a.accepts(b, wires, false, true));
                    assertEquals(a == BIG && b == BIG, a.accepts(b, wires, true, true));
                }
            }
        }
    }

    @Test
    void ordinaryAndMultiCoilsNeverJoinBig() {
        for (ConnectorType t : values()) {
            for (boolean multi : new boolean[] {false, true}) {
                assertFalse(t.accepts(BIG, 0, multi, false));
                assertFalse(BIG.accepts(t, 0, multi, false));
            }
        }
    }
}
