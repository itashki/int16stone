package com.aerostone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Sides are Direction.get3DDataValue indices: 0 down, 1 up, 2 north, 3 south, 4 west, 5 east. */
class WireAimTest {
    private static final int UP = 1, DOWN = 0, WEST = 4, EAST = 5, DOWN_MASK = 1, DOWN_WEST_MASK = 1 | 1 << WEST;

    @Test
    void pipeCoreGivesClickedFace() {
        assertEquals(UP, WireAim.pipe(0.1, 0.18, -0.1, UP));
    }

    @Test
    void pipeArmGivesDominantAxis() {
        assertEquals(EAST, WireAim.pipe(0.4, 0.05, 0, UP));
    }

    @Test
    void floorWireEdge() {
        assertEquals(EAST, WireAim.surface(0.45, -0.45, 0.1, DOWN_MASK));
    }

    @Test
    void floorWireIgnoresPointAboveItsSlab() {
        assertEquals(-1, WireAim.surface(0.45, -0.2, 0.1, DOWN_MASK));
    }

    @Test
    void twoFacesPickTheSlabHoldingThePoint() {
        // on the west wall the side lies in its plane, here towards the floor
        assertEquals(DOWN, WireAim.surface(-0.45, -0.2, 0.1, DOWN_WEST_MASK));
    }
}
