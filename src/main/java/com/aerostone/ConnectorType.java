package com.aerostone;

/**
 * A dispatcher feeds into every channel it is wired on either the emitter it sits on, or what the receivers on the relay block under it read.
 * A relay connector passes each channel on.
 * A receiver connector is what the block under it reads.
 * A big connector joins only big wires, to other big connectors. Block wires and the Signal Relay and Signal Reader Relay blocks it sits on are its other links, handled outside accepts().
 */
public enum ConnectorType {
    DISPATCHER, RELAY, RECEIVER, BIG;

    /** Whether a connector of this type takes a new wire to one of type {@code other}, given its {@code wires}. A multi wire joins two relays only, and a receiver takes one wire, never from another receiver. A wire needs both ends to accept it. */
    public boolean accepts(ConnectorType other, int wires, boolean multi, boolean big) {
        if (big || this == BIG || other == BIG) return big && this == BIG && other == BIG;
        if (multi) return this == RELAY && other == RELAY;
        return this != RECEIVER || (other != RECEIVER && wires == 0);
    }
}
