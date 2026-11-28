package com.aerostone;

/** A dispatcher feeds the transmitter it sits on into the network, a relay only passes signals on, and a receiver is what a Signal Receiver reads. */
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
