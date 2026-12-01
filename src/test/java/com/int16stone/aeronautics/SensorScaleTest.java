package com.int16stone.aeronautics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.int16stone.SignalNetwork;
import org.junit.jupiter.api.Test;

class SensorScaleTest {
    static final int MAX = SignalNetwork.MAX_SIGNAL;

    @Test
    void fullScalesAndClamps() {
        assertEquals(0, SensorScale.full(0, 10));
        assertEquals(MAX, SensorScale.full(10, 10));
        assertEquals(-MAX, SensorScale.full(-10, 10));
        assertEquals(Math.round(MAX / 2.0), SensorScale.full(5, 10));
        assertEquals(MAX, SensorScale.full(99, 10));
        assertEquals(-MAX, SensorScale.full(-99, 10));
        assertEquals(0, SensorScale.full(5, 0));
        assertEquals(0, SensorScale.full(5, -3));
    }

    @Test
    void gimbalFollowsTheFace() {
        double x = Math.PI / 2, z = -Math.PI / 4;
        int fx = SensorScale.full(x, Math.PI), fz = SensorScale.full(z, Math.PI);
        assertEquals(fz, SensorScale.gimbal(1, 0, x, z));   // EAST
        assertEquals(-fz, SensorScale.gimbal(-1, 0, x, z)); // WEST
        assertEquals(fx, SensorScale.gimbal(0, 1, x, z));   // SOUTH
        assertEquals(-fx, SensorScale.gimbal(0, -1, x, z)); // NORTH
        assertEquals(SignalNetwork.NONE, SensorScale.gimbal(0, 0, x, z));
    }
}
