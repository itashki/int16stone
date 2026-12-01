package com.int16stone.create;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GearboxSpeedTest {
    @Test
    void inRangeSignalIsTheRpm() {
        assertEquals(0, GearboxSpeed.rpm(0));
        assertEquals(100, GearboxSpeed.rpm(100));
        assertEquals(-100, GearboxSpeed.rpm(-100));
        assertEquals(256, GearboxSpeed.rpm(256));
        assertEquals(-256, GearboxSpeed.rpm(-256));
    }

    @Test
    void outOfRangeSignalIsClamped() {
        assertEquals(256, GearboxSpeed.rpm(300));
        assertEquals(-256, GearboxSpeed.rpm(-300));
        assertEquals(-256, GearboxSpeed.rpm(Integer.MIN_VALUE));
        assertEquals(256, GearboxSpeed.rpm(Short.MAX_VALUE));
        assertEquals(-256, GearboxSpeed.rpm(Short.MIN_VALUE));
    }
}
