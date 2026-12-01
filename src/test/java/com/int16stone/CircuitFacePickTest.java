package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.int16stone.client.CircuitFacePick;
import org.junit.jupiter.api.Test;

class CircuitFacePickTest {
    @Test
    void frontOnSeesSouth() {
        assertEquals(3, CircuitFacePick.pick(0, 0, 0.2, -0.3));
    }

    @Test
    void rotatedViewsSeeOtherFaces() {
        assertEquals(4, CircuitFacePick.pick(90, 0, 0, 0));
        assertEquals(5, CircuitFacePick.pick(-90, 0, 0, 0));
        assertEquals(1, CircuitFacePick.pick(0, 90, 0, 0));
        assertEquals(0, CircuitFacePick.pick(0, -90, 0, 0));
    }

    @Test
    void tiltedViewHitsTopNearTheTopEdge() {
        assertEquals(1, CircuitFacePick.pick(0, 45, 0, 0.6));
    }

    @Test
    void missOutsideTheCube() {
        assertEquals(-1, CircuitFacePick.pick(0, 0, 0.6, 0));
        assertEquals(-1, CircuitFacePick.pick(30, 25, 0, 1.5));
    }
}
