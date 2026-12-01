package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EncoderUnitsTest {
    @Test
    void unstackableItemIsSixtyFourUnits() {
        assertEquals(64, EncoderUnits.units(1, 1));
    }

    @Test
    void oneItemIsStackUnitsOverStackSize() {
        assertEquals(4, EncoderUnits.units(1, 16));
        assertEquals(1, EncoderUnits.units(1, 64));
    }

    @Test
    void fullStackIsSixtyFourUnitsForAnyStackSize() {
        assertEquals(64, EncoderUnits.units(16, 16));
        assertEquals(64, EncoderUnits.units(64, 64));
        assertEquals(64, EncoderUnits.units(1, 1));
    }

    @Test
    void partialStackScalesLinearly() {
        assertEquals(12, EncoderUnits.units(3, 16));
    }

    @Test
    void emptyAndNonPositiveGiveNothing() {
        assertEquals(0, EncoderUnits.units(0, 64));
        assertEquals(0, EncoderUnits.units(-3, 1));
    }

    @Test
    void addAddsAndClampsToSignalRange() {
        assertEquals(68, EncoderUnits.add(4, 16, 16));
        assertEquals(SignalNetwork.MAX_SIGNAL, EncoderUnits.add(SignalNetwork.MAX_SIGNAL - 1, 64, 64));
    }
}
