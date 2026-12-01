package com.int16stone.create;

/** The output RPM of a signal gearbox: the signal clamped to -256..256 (Create's default max speed). No Create imports, so it is unit-tested alone. */
public final class GearboxSpeed {
    public static final int MAX_RPM = 256;

    private GearboxSpeed() {
    }

    /** The signal itself as RPM, signed, clamped to +-{@link #MAX_RPM}. */
    public static int rpm(int signal) {
        return Math.max(-MAX_RPM, Math.min(signal, MAX_RPM));
    }
}
