package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class SignalLampTest {
    private static int[] signals(int channel, int v) {
        int[] s = new int[SignalNetwork.CHANNELS];
        Arrays.fill(s, SignalNetwork.NONE);
        s[channel] = v;
        return s;
    }

    @Test
    void aPinWithoutASignalReadsItsSetting() {
        assertEquals(120, SignalLamp.read(SignalLamp.RED, null, -1, 120));
        assertEquals(7, SignalLamp.read(SignalLamp.INTENSITY, signals(3, SignalNetwork.NONE), -1, 7));
        // a signal on another channel than the pin's is none to it
        assertEquals(9, SignalLamp.read(SignalLamp.INTENSITY, signals(3, 2), 4, 9));
    }

    @Test
    void aSignalOverridesTheSettingEvenAtZero() {
        assertEquals(0, SignalLamp.read(SignalLamp.GREEN, signals(0, 0), -1, 255));
        assertEquals(42, SignalLamp.read(SignalLamp.BLUE, signals(5, 42), 5, 255));
    }

    @Test
    void signalsClampToEightBitsAndLightLevels() {
        assertEquals(255, SignalLamp.read(SignalLamp.RED, signals(0, 1000), -1, 0));
        assertEquals(0, SignalLamp.read(SignalLamp.RED, signals(0, -5), -1, 100));
        assertEquals(15, SignalLamp.read(SignalLamp.INTENSITY, signals(0, 16), -1, 0));
        assertEquals(0, SignalLamp.read(SignalLamp.INTENSITY, signals(0, -1), -1, 15));
    }

    @Test
    void rgbPacksTheColour() {
        assertEquals(0x12AB34, SignalLamp.rgb(new int[] {0x12, 0xAB, 0x34, 15}));
    }

    @Test
    void theSocketSitsOnTheFacingSide() {
        // the middle of the socket face moves to that side's centre
        // steps per facing, in Direction.get3DDataValue order: down, up, north, south, west, east
        int[][] steps = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        for (int d = 0; d < 6; d++) {
            double[] p = SignalLamp.turn(d, 8, 8, 0);
            assertArrayEquals(new double[] {8 + 8 * steps[d][0], 8 + 8 * steps[d][1], 8 + 8 * steps[d][2]}, p, 1e-9, "facing " + d);
        }
    }

    @Test
    void pinTipsMatchTheModel() {
        // north: red top-left from the front (+x is the viewer's left), one pixel inside the face
        assertArrayEquals(new double[] {11, 11, 1}, SignalLamp.tip(SignalLamp.NORTH, SignalLamp.RED));
        assertArrayEquals(new double[] {5, 5, 1}, SignalLamp.tip(SignalLamp.NORTH, SignalLamp.INTENSITY));
        assertArrayEquals(new double[] {5, 11, 15}, SignalLamp.tip(SignalLamp.SOUTH, SignalLamp.RED));
        assertArrayEquals(new double[] {15, 11, 11}, SignalLamp.tip(SignalLamp.EAST, SignalLamp.RED));
        // up: the face's top turns to the south; down: to the north
        assertArrayEquals(new double[] {11, 15, 11}, SignalLamp.tip(SignalLamp.UP, SignalLamp.RED));
        assertArrayEquals(new double[] {11, 1, 5}, SignalLamp.tip(SignalLamp.DOWN, SignalLamp.RED));
    }

    @Test
    void aClickTakesTheNearestPin() {
        for (int d = 0; d < 6; d++) {
            for (int pin = 0; pin < SignalLamp.PINS; pin++) {
                double[] p = SignalLamp.tip(d, pin);
                assertEquals(pin, SignalLamp.nearest(d, p[0], p[1], p[2]));
            }
        }
    }
}
