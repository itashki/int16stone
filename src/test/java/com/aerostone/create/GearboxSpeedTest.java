package com.aerostone.create;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GearboxSpeedTest {
    @Test
    void zeroSignalIsOneRpm() {
        assertEquals(1, GearboxSpeed.rpm(0));
    }

    @Test
    void maxSignalIsTwoFiftySixRpm() {
        assertEquals(256, GearboxSpeed.rpm(255));
    }

    @Test
    void midSignalAddsOne() {
        assertEquals(128, GearboxSpeed.rpm(127));
    }

    @Test
    void outOfRangeSignalIsClamped() {
        assertEquals(256, GearboxSpeed.rpm(300));
        assertEquals(1, GearboxSpeed.rpm(-5));
    }
}
