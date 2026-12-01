package com.int16stone.aeronautics;

import com.int16stone.SignalNetwork;

/** Maps a sensor reading onto the full int16 signal range. Pure math, no Minecraft or Simulated imports. */
public final class SensorScale {
    private SensorScale() {}

    /** The signed fraction {@code value / fullScale} times MAX_SIGNAL, rounded and clamped; 0 if fullScale <= 0. */
    public static int full(double value, double fullScale) {
        if (!(fullScale > 0)) return 0;
        long v = Math.round(value / fullScale * SignalNetwork.MAX_SIGNAL);
        return (int) Math.max(-SignalNetwork.MAX_SIGNAL, Math.min(SignalNetwork.MAX_SIGNAL, v));
    }

    /** Gimbal angle on a pedestal face with unit step (stepX, stepZ): EAST +Z, WEST -Z, SOUTH +X, NORTH -X; up/down NONE. */
    public static int gimbal(int stepX, int stepZ, double xAngle, double zAngle) {
        if (stepX != 0) return stepX * full(zAngle, Math.PI);
        if (stepZ != 0) return stepZ * full(xAngle, Math.PI);
        return SignalNetwork.NONE;
    }
}
