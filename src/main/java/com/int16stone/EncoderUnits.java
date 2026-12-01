package com.int16stone;

/** Pure item-count rules of the Block Encoder (unit-tested, no game classes). */
public final class EncoderUnits {
    /** Units of one full stack, whatever the item: 1 unstackable item = 64, a 64-stack = 64 items = 64 units. */
    static final int STACK_UNITS = 64;

    private EncoderUnits() {}

    /** Units of {@code count} items whose stack size is {@code maxStack}: each item is worth STACK_UNITS / maxStack. */
    public static int units(int count, int maxStack) {
        if (count <= 0 || maxStack <= 0) return 0;
        return (int) Math.min(SignalNetwork.MAX_SIGNAL, (long) count * STACK_UNITS / maxStack);
    }

    /** Adds one stack's units to {@code total}, clamped to the signal range. */
    public static int add(int total, int count, int maxStack) {
        return (int) Math.min(SignalNetwork.MAX_SIGNAL, (long) total + units(count, maxStack));
    }
}
