package com.int16stone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        // pads bucketed in BREAK-sized cells: only pads in neighbouring cells can be close enough to pair
        Map<Long, List<Integer>> cells = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Pad a = pads.get(i);
            cells.computeIfAbsent(cell(cx(a.x), cx(a.y), cx(a.z)), k -> new ArrayList<>(2)).add(i);
        }
        List<double[]> cands = new ArrayList<>(); // {d2, i, j}
        for (int i = 0; i < n; i++) {
            Pad a = pads.get(i);
            int x = cx(a.x), y = cx(a.y), z = cx(a.z);
            for (int ox = -1; ox <= 1; ox++) for (int oy = -1; oy <= 1; oy++) for (int oz = -1; oz <= 1; oz++) {
                List<Integer> near = cells.get(cell(x + ox, y + oy, z + oz));
                if (near == null) continue;
                for (int j : near) {
                    if (j <= i) continue;
                    Pad b = pads.get(j);
                    if (a.nx * b.nx + a.ny * b.ny + a.nz * b.nz > -MAX_ANGLE_COS) continue;
                    double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z;
                    double d2 = dx * dx + dy * dy + dz * dz;
                    double max = was[i] == j && was[j] == i ? BREAK : JOIN;
                    if (d2 <= max * max) cands.add(new double[] {d2, i, j});
                }
            }
        }
        cands.sort(Comparator.<double[]>comparingDouble(c -> c[0]).thenComparingDouble(c -> c[1]).thenComparingDouble(c -> c[2]));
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

    private static int cx(double v) {
        return (int) Math.floor(v / BREAK);
    }

    private static long cell(int x, int y, int z) {
        return ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | (long) z & 0x1FFFFF;
    }
}
