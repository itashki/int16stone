package com.aerostone;

/**
 * A dispatcher feeds into every channel it is wired on either the emitter it sits on, or what the receivers on the relay block under it read.
 * A relay connector passes each channel on.
 * A receiver connector is what the block under it reads.
 * A big connector joins only other big connectors, by big wires, and nothing else.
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
