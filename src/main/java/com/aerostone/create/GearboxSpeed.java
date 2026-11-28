package com.aerostone.create;

/** The output RPM of a signal gearbox: signal 0-255 maps to 1-256 RPM. No Create imports, so it is unit-tested alone. */
public final class GearboxSpeed {
    public static final int MAX_SIGNAL = 255;

    private GearboxSpeed() {
    }

    /** {@code signal + 1}, with the signal clamped to 0-255 so the RPM stays in 1-256. */
    public static int rpm(int signal) {
        return Math.max(0, Math.min(signal, MAX_SIGNAL)) + 1;
    }
}
