package com.aerostone;

/** Which side of a block wire a click aims at. Sides are {@code Direction.get3DDataValue} indices; offsets are in blocks from the cell centre. */
public final class WireAim {
    /** Half the 6 px pipe core. */
    static final double CORE = 3 / 16.0;
    /** A surface wire is 2 px thick. */
    static final double SLAB = 2 / 16.0;

    private WireAim() {}

    /** A pipe: the dominant axis outside the core, else the clicked face. */
    public static int pipe(double x, double y, double z, int face) {
        return Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) <= CORE ? face : dominant(x, y, z);
    }

    /** A surface wire on the faces in {@code mask} (bit per face side): the dominant direction in the plane of the face whose slab holds the point, or -1. */
    public static int surface(double x, double y, double z, int mask) {
        double[] c = {-y, y, -z, z, -x, x};
        int wall = -1;
        double depth = 0.5 - SLAB - 1e-3;
        for (int i = 0; i < 6; i++) {
            if ((mask >> i & 1) != 0 && c[i] > depth) {
                wall = i;
                depth = c[i];
            }
        }
        if (wall < 0) return -1;
        // the wall's own axis does not count: the side lies in the face's plane
        return dominant(wall / 2 == 2 ? 0 : x, wall / 2 == 0 ? 0 : y, wall / 2 == 1 ? 0 : z);
    }

    private static int dominant(double x, double y, double z) {
        double ax = Math.abs(x), ay = Math.abs(y), az = Math.abs(z);
        if (ay >= ax && ay >= az) return y > 0 ? 1 : 0;
        if (az >= ax) return z > 0 ? 3 : 2;
        return x > 0 ? 5 : 4;
    }
}
