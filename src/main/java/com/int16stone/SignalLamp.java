package com.int16stone;

/**
 * The pure parts of the Signal Lamp: what each pin reads and where the pins stand. Unit-tested.
 * Pins (= ports): red, green and blue (8 bits each, 0-255) and intensity (a vanilla light level, 0-15).
 * A pin with a signal (0 included) reads it, clamped; a pin without one reads its GUI setting.
 */
public final class SignalLamp {
    public static final int RED = 0, GREEN = 1, BLUE = 2, INTENSITY = 3, PINS = 4;
    /** Facings as {@code Direction.get3DDataValue()} numbers them; kept here so this class needs no Minecraft classes. */
    public static final int DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;
    public static final String[] NAMES = {"red", "green", "blue", "intensity"};
    /** What a new lamp's pins are set to: full white at full light. */
    public static final int[] DEFAULTS = {255, 255, 255, 15};
    /** Recess depth and pin tip, in pixels from the socket face. */
    public static final int RECESS = 4, TIP = 1;
    // the pins' centres {x, y} on the socket face of a lamp facing north (socket at z 0); seen from the front, +x is left
    private static final int[][] PIN_XY = {{11, 11}, {5, 11}, {11, 5}, {5, 5}};

    private SignalLamp() {}

    public static int max(int pin) {
        return pin == INTENSITY ? 15 : 255;
    }

    public static int clamp(int pin, int v) {
        return Math.max(0, Math.min(max(pin), v));
    }

    /** What pin {@code pin} reads from {@code signals} (null for none): the value on {@code channel}, or the biggest for -1; its setting while that is no signal. */
    public static int read(int pin, int[] signals, int channel, int setting) {
        int v = signals == null ? SignalNetwork.NONE : channel < 0 ? SignalNetwork.max(signals) : signals[channel];
        return clamp(pin, v == SignalNetwork.NONE ? setting : v);
    }

    /** 0xRRGGBB from the read red, green and blue pins. */
    public static int rgb(int[] values) {
        return values[RED] << 16 | values[GREEN] << 8 | values[BLUE];
    }

    /** A point given in pixels on a lamp facing north, moved to where it is on a lamp facing {@code facing} (see {@link #NORTH}), the way the blockstate turns the model. */
    public static double[] turn(int facing, double x, double y, double z) {
        return switch (facing) {
            case SOUTH -> new double[] {16 - x, y, 16 - z};
            case EAST -> new double[] {16 - z, y, x};
            case WEST -> new double[] {z, y, 16 - x};
            case DOWN -> new double[] {x, z, 16 - y}; // x=90: north to down, the face's top to north
            case UP -> new double[] {x, 16 - z, y}; // x=270: north to up, the face's top to south
            default -> new double[] {x, y, z}; // NORTH
        };
    }

    /** The tip of pin {@code pin} in pixels: where its wires attach. */
    public static double[] tip(int facing, int pin) {
        return turn(facing, PIN_XY[pin][0], PIN_XY[pin][1], TIP);
    }

    /** The middle of the socket face, in pixels: the pins stand around it. */
    public static double[] centre(int facing) {
        return turn(facing, 8, 8, 0);
    }

    /** The pin nearest to a point given in pixels (a click). */
    public static int nearest(int facing, double x, double y, double z) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < PINS; i++) {
            double[] p = tip(facing, i);
            double d = (p[0] - x) * (p[0] - x) + (p[1] - y) * (p[1] - y) + (p[2] - z) * (p[2] - z);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }
}
