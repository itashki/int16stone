package com.int16stone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Which Signal Contacts touch: pure, unit-tested. A pad is its centre and outward normal in world space. Two pads pair
 * when they face each other (normals within {@link #MAX_ANGLE_COS} of opposite) and their centres are within
 * {@link #JOIN} blocks; a pair already joined holds until {@link #BREAK}, so a swaying ship does not flicker. Each pad
 * pairs with at most one other, the nearest first.
 */
public final class ContactPairing {
    public static final double JOIN = 0.35;
    public static final double BREAK = 0.5;
    /** cos 25 degrees: how far from face to face two pads may tilt. */
    public static final double MAX_ANGLE_COS = Math.cos(Math.toRadians(25));

    public record Pad(double x, double y, double z, double nx, double ny, double nz) {}

    /** A contact's pins, one in a socket on each side but the pad's; each is a wire end (a port). */
    public static final int PORTS = 5;

    private ContactPairing() {}

    /** The side pin {@code port} stands on, as {@code Direction.get3DDataValue()} numbers sides: every side in that order but {@code facing}. */
    public static int side(int facing, int port) {
        return port < facing ? port : port + 1;
    }

    /**
     * Per pad, the index of the pad it pairs with, or -1. {@code was[i]} is the pad that pad i was paired with last time
     * (or -1); such a pair gets the looser {@link #BREAK} distance.
     */
    public static int[] pair(List<Pad> pads, int[] was) {
        int n = pads.size();
        List<double[]> cands = new ArrayList<>(); // {d2, i, j}
        for (int i = 0; i < n; i++) {
            Pad a = pads.get(i);
            for (int j = i + 1; j < n; j++) {
                Pad b = pads.get(j);
                if (a.nx * b.nx + a.ny * b.ny + a.nz * b.nz > -MAX_ANGLE_COS) continue;
                double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
                double d2 = dx * dx + dy * dy + dz * dz;
                double max = was[i] == j && was[j] == i ? BREAK : JOIN;
                if (d2 <= max * max) cands.add(new double[] {d2, i, j});
            }
        }
        cands.sort((p, q) -> Double.compare(p[0], q[0]));
        int[] out = new int[n];
        Arrays.fill(out, -1);
        for (double[] c : cands) {
            int i = (int) c[1], j = (int) c[2];
            if (out[i] < 0 && out[j] < 0) {
                out[i] = j;
                out[j] = i;
            }
        }
        return out;
    }
}
