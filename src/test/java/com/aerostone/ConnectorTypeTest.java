package com.aerostone;

import static com.aerostone.ConnectorType.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConnectorTypeTest {
    @Test
    void relayTakesOneDispatcher() {
        assertTrue(RELAY.accepts(DISPATCHER, 0, 0));
        assertFalse(RELAY.accepts(DISPATCHER, 1, 1));
    }

    @Test
    void relayWithDispatcherStillTakesOthers() {
        assertTrue(RELAY.accepts(RELAY, 1, 1));
        assertTrue(RELAY.accepts(RECEIVER, 1, 1));
    }

    @Test
    void receiverTakesOneWireFromRelayOrDispatcher() {
        assertTrue(RECEIVER.accepts(RELAY, 0, 0));
        assertTrue(RECEIVER.accepts(DISPATCHER, 0, 0));
        assertFalse(RECEIVER.accepts(RELAY, 1, 0));
        assertFalse(RECEIVER.accepts(DISPATCHER, 1, 1));
    }

    @Test
    void receiversNeverWireToReceivers() {
        assertFalse(RECEIVER.accepts(RECEIVER, 0, 0));
    }

    @Test
    void dispatcherHasNoLimitOfItsOwn() {
        for (ConnectorType t : values()) assertTrue(DISPATCHER.accepts(t, 5, 0));
    }
}
