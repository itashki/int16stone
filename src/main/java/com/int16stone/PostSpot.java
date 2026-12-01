package com.int16stone;

/**
 * Where a plate's post stands, in pixels for a plate facing north (its front is the north edge, z 0).
 * LEFT and RIGHT are the back corners, so a gate's inputs sit behind its label and its output in front.
 * Pure: unit-tested.
 */
public enum PostSpot {
    FRONT(8, 2), BACK(8, 14), LEFT(2, 14), RIGHT(14, 14), CENTRE(8, 8);

    public final int x, z;

    PostSpot(int x, int z) {
        this.x = x;
        this.z = z;
    }

    /** The post's centre as {x, z} pixels after {@code turns} clockwise quarter turns seen from above (north 0, east 1, south 2, west 3). */
    public int[] at(int turns) {
        int px = x, pz = z;
        for (int i = 0; i < (turns & 3); i++) {
            int t = px;
            px = 16 - pz;
            pz = t;
        }
        return new int[] {px, pz};
    }

    /** The index in {@code spots} of the post nearest to the pixel point (x, z) on a plate turned by {@code turns}; -1 for no posts. */
    public static int nearest(PostSpot[] spots, int turns, double x, double z) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < spots.length; i++) {
            int[] p = spots[i].at(turns);
            double d = (p[0] - x) * (p[0] - x) + (p[1] - z) * (p[1] - z);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }
}
