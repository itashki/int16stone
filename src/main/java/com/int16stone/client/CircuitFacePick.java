package com.int16stone.client;

/**
 * Which face of a unit cube centred at the origin is under the mouse. The view rotates the cube by
 * Rx(pitch) * Ry(yaw) (degrees, right-handed) and looks down -z; the mouse offset is in block units, x right and y up.
 */
public final class CircuitFacePick {
    private CircuitFacePick() {
    }

    /** The {@code Direction} ordinal (down, up, north, south, west, east) of the visible face hit, or -1 for a miss. */
    public static int pick(double yawDeg, double pitchDeg, double mx, double my) {
        // the ray (mx, my, t) in view space, mapped back into cube space by Ry(-yaw) * Rx(-pitch)
        double[] o = back(yawDeg, pitchDeg, mx, my, 0), d = back(yawDeg, pitchDeg, 0, 0, 1);
        double near = Double.NEGATIVE_INFINITY, far = Double.POSITIVE_INFINITY;
        int axis = -1;
        for (int a = 0; a < 3; a++) {
            if (Math.abs(d[a]) < 1e-9) {
                if (Math.abs(o[a]) > 0.5) return -1;
                continue;
            }
            double t1 = (-0.5 - o[a]) / d[a], t2 = (0.5 - o[a]) / d[a];
            near = Math.max(near, Math.min(t1, t2));
            if (Math.max(t1, t2) < far) {
                far = Math.max(t1, t2);
                axis = a;
            }
        }
        if (near > far || axis < 0) return -1;
        boolean pos = d[axis] > 0; // the face nearest the viewer is where the ray leaves, going toward +z
        return axis == 0 ? (pos ? 5 : 4) : axis == 1 ? (pos ? 1 : 0) : (pos ? 3 : 2);
    }

    /** True when {@code face} points toward the viewer, so the signs behind the cube are not drawn over the front ones. */
    public static boolean faces(double yawDeg, double pitchDeg, net.minecraft.core.Direction face) {
        double[] d = back(yawDeg, pitchDeg, 0, 0, 1);
        return d[0] * face.getStepX() + d[1] * face.getStepY() + d[2] * face.getStepZ() > 0;
    }

    private static double[] back(double yaw, double pitch, double x, double y, double z) {
        double p = Math.toRadians(-pitch), w = Math.toRadians(-yaw);
        double y1 = y * Math.cos(p) - z * Math.sin(p), z1 = y * Math.sin(p) + z * Math.cos(p);
        return new double[] {x * Math.cos(w) + z1 * Math.sin(w), y1, -x * Math.sin(w) + z1 * Math.cos(w)};
    }
}
