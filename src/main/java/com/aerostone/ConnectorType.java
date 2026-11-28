package com.aerostone;

/**
 * A dispatcher feeds the emitter it sits on into every channel it is wired on. On a relay block it feeds what the receivers there read: a channelled receiver (multi or big wire of its own) takes the channels as is, so a coloured dispatcher gives its own colour; any other receiver's value goes on every channel.
 * A relay connector passes each channel on.
 * A receiver connector is what the block under it reads.
 * A big connector joins only big wires, to other big connectors. Block wires and the Signal Relay and Signal Reader Relay blocks it sits on are its other links, handled outside accepts().
 */
public enum ConnectorType {
    DISPATCHER, RELAY, RECEIVER, BIG;

    /** Whether a connector of this type takes a new wire to one of type {@code other}, given its {@code wires}. A multi wire follows the coloured rules (any pair but big), and a receiver takes one wire, never from another receiver. A wire needs both ends to accept it. */
    public boolean accepts(ConnectorType other, int wires, boolean multi, boolean big) {
        if (big || this == BIG || other == BIG) return big && this == BIG && other == BIG;
        return this != RECEIVER || (other != RECEIVER && wires == 0);
    }
}
