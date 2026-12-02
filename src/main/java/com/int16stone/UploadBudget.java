package com.int16stone;

/**
 * One player's allowance for sending data to the server (punch cards, blueprints, circuit edits): a bucket of bytes
 * that refills at a steady rate. Pure logic, unit-tested; the server keeps one per player and a client keeps its own
 * to hold an upload back instead of having it refused.
 */
public final class UploadBudget {
    /** What the smallest upload costs, so a flood of tiny packets runs out too. */
    public static final int MIN_COST = 1024;

    private double bytes = Double.NaN; // NaN: never used, so full
    private long last;

    /** The most the bucket holds: a full card must fit, and a few seconds' worth so quick edits pass in a burst. */
    public static long capacity(long bytesPerSecond, long maxCardBytes) {
        return Math.max(maxCardBytes, 4 * bytesPerSecond);
    }

    private static long cost(long size, long capacity) {
        return Math.max(MIN_COST, Math.min(size, capacity)); // an upload bigger than the bucket takes all of a full one
    }

    private void refill(long nowMillis, long bytesPerSecond, long capacity) {
        if (Double.isNaN(bytes)) bytes = capacity;
        else bytes = Math.min(capacity, bytes + Math.max(0, nowMillis - last) / 1000.0 * bytesPerSecond);
        last = nowMillis;
    }

    /** Milliseconds until an upload of {@code size} bytes fits; 0 when it fits now. Takes nothing. */
    public long wait(long nowMillis, long size, long bytesPerSecond, long capacity) {
        refill(nowMillis, bytesPerSecond, capacity);
        double missing = cost(size, capacity) - bytes;
        return missing <= 0 ? 0 : (long) Math.ceil(missing * 1000 / Math.max(1, bytesPerSecond));
    }

    /** Takes an upload of {@code size} bytes out of the bucket if it fits; false leaves the bucket as it was. */
    public boolean take(long nowMillis, long size, long bytesPerSecond, long capacity) {
        if (wait(nowMillis, size, bytesPerSecond, capacity) > 0) return false;
        bytes -= cost(size, capacity);
        return true;
    }
}
