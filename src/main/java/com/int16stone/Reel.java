package com.int16stone;

/** Pure decision for the reeling sound. */
public final class Reel {
    /** Blocks per tick below which a length change is jitter, not reeling. */
    public static final double DEADBAND = 0.02;
    public static final float PAY_OUT = 0.7f;
    public static final float WIND_IN = 1.3f;

    private Reel() {}

    /** 0 for no sound, a low pitch while paying out (longer), a high one while winding in. */
    public static float pitch(double before, double now) {
        if (Double.isNaN(before) || Math.abs(now - before) <= DEADBAND) return 0;
        return now > before ? PAY_OUT : WIND_IN;
    }
}
