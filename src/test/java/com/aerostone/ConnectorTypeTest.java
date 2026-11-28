package com.aerostone;

import static com.aerostone.ConnectorType.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConnectorTypeTest {
    @Test
    void relayTakesManyDispatchers() {
        assertTrue(RELAY.accepts(DISPATCHER, 3, false));
    }

    @Test
    void relayWithDispatcherStillTakesOthers() {
        assertTrue(RELAY.accepts(RELAY, 1, false));
        assertTrue(RELAY.accepts(RECEIVER, 1, false));
    }

    @Test
    void receiverTakesOneWireFromRelayOrDispatcher() {
        assertTrue(RECEIVER.accepts(RELAY, 0, false));
        assertTrue(RECEIVER.accepts(DISPATCHER, 0, false));
        assertFalse(RECEIVER.accepts(RELAY, 1, false));
        assertFalse(RECEIVER.accepts(DISPATCHER, 1, false));
    }

    @Test
    void receiversNeverWireToReceivers() {
        assertFalse(RECEIVER.accepts(RECEIVER, 0, false));
    }

    @Test
    void dispatcherHasNoLimitOfItsOwn() {
        for (ConnectorType t : values()) assertTrue(DISPATCHER.accepts(t, 5, false));
    }

    @Test
    void multiWireJoinsRelaysOnly() {
        assertTrue(RELAY.accepts(RELAY, 0, true));
        assertFalse(RELAY.accepts(DISPATCHER, 0, true));
        assertFalse(RELAY.accepts(RECEIVER, 0, true));
        assertFalse(DISPATCHER.accepts(RELAY, 0, true));
        assertFalse(RECEIVER.accepts(RELAY, 0, true));
    }
}
