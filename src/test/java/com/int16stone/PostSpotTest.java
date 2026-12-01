package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PostSpotTest {
    // turns: north 0, east 1, south 2, west 3; x grows east, z grows south
    @Test
    void frontFollowsFacing() {
        assertArrayEquals(new int[] {8, 2}, PostSpot.FRONT.at(0));
        assertArrayEquals(new int[] {14, 8}, PostSpot.FRONT.at(1));
        assertArrayEquals(new int[] {8, 14}, PostSpot.FRONT.at(2));
        assertArrayEquals(new int[] {2, 8}, PostSpot.FRONT.at(3));
    }

    @Test
    void leftAndRightAreTheBackCornersOnTheBlockGatesSides() {
        // facing north: the back is south, left is west; facing east: the back is west, left is north
        assertArrayEquals(new int[] {2, 14}, PostSpot.LEFT.at(0));
        assertArrayEquals(new int[] {2, 2}, PostSpot.LEFT.at(1));
        assertArrayEquals(new int[] {14, 14}, PostSpot.RIGHT.at(0));
        assertArrayEquals(new int[] {2, 14}, PostSpot.RIGHT.at(1));
    }

    @Test
    void backIsOppositeFrontAndCentreNeverMoves() {
        for (int t = 0; t < 4; t++) {
            int[] f = PostSpot.FRONT.at(t), b = PostSpot.BACK.at(t);
            assertEquals(16, f[0] + b[0]);
            assertEquals(16, f[1] + b[1]);
            assertArrayEquals(new int[] {8, 8}, PostSpot.CENTRE.at(t));
        }
    }

    @Test
    void fourTurnsComeBack() {
        for (PostSpot s : PostSpot.values()) assertArrayEquals(s.at(0), s.at(4));
    }

    @Test
    void aClickPicksTheNearestPost() {
        PostSpot[] gate = {PostSpot.LEFT, PostSpot.RIGHT, PostSpot.FRONT};
        assertEquals(0, PostSpot.nearest(gate, 0, 1, 12));  // back left: A
        assertEquals(1, PostSpot.nearest(gate, 0, 15, 13)); // back right: B
        assertEquals(2, PostSpot.nearest(gate, 0, 8, 0));   // north edge: output
        // turned to face east, the output is on the east edge and A in the north-west corner
        assertEquals(2, PostSpot.nearest(gate, 1, 15, 8));
        assertEquals(0, PostSpot.nearest(gate, 1, 3, 1));
        assertEquals(-1, PostSpot.nearest(new PostSpot[0], 0, 8, 8));
    }
}
