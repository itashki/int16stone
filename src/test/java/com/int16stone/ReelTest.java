package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReelTest {
    @Test
    void silentOnNaNAndInsideDeadband() {
        assertEquals(0f, Reel.pitch(Double.NaN, 5));
        assertEquals(0f, Reel.pitch(5, 5.01));
        assertEquals(0f, Reel.pitch(5, 4.99));
    }

    @Test
    void lowerWhenPayingOutHigherWhenWindingIn() {
        assertEquals(Reel.PAY_OUT, Reel.pitch(5, 5.1));
        assertEquals(Reel.WIND_IN, Reel.pitch(5, 4.9));
    }
}
