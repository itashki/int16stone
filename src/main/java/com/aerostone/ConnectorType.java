package com.aerostone;

/**
 * A dispatcher feeds into its network either the emitter it sits on, or what the receivers on the relay or reader relay under it read.
 * A relay connector only passes signals on.
 * A receiver connector is what the block under it reads.
 */
public enum ConnectorType {
    DISPATCHER, RELAY, RECEIVER;

    /** Whether a connector of this type takes a new wire to one of type {@code other}, given its {@code wires} and how many of them end at a dispatcher. A wire needs both ends to accept it. */
    public boolean accepts(ConnectorType other, int wires, int dispatchers) {
        return switch (this) {
            case DISPATCHER -> true;
            case RELAY -> other != DISPATCHER || dispatchers == 0;
            case RECEIVER -> other != RECEIVER && wires == 0;
        };
    }
}
