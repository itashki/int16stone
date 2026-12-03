package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ContactPairingTest {
    private static ContactPairing.Pad east(double x) {
        return new ContactPairing.Pad(x, 0, 0, 1, 0, 0);
    }

    private static ContactPairing.Pad west(double x) {
        return new ContactPairing.Pad(x, 0, 0, -1, 0, 0);
    }

    private static int[] none(int n) {
        int[] a = new int[n];
        java.util.Arrays.fill(a, -1);
        return a;
    }

    @Test
    void portsCoverEverySideButThePad() {
        for (int facing = 0; facing < 6; facing++) {
            java.util.Set<Integer> sides = new java.util.HashSet<>();
            for (int p = 0; p < ContactPairing.PORTS; p++) sides.add(ContactPairing.side(facing, p));
            sides.add(facing);
            org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of(0, 1, 2, 3, 4, 5), sides);
        }
    }

    @Test
    void touchingPadsFacingEachOtherPair() {
        assertArrayEquals(new int[] {1, 0}, ContactPairing.pair(List.of(east(0), west(0)), none(2)));
    }

    @Test
    void sameFacingNeverPairs() {
        assertArrayEquals(new int[] {-1, -1}, ContactPairing.pair(List.of(east(0), east(0.1)), none(2)));
    }

    @Test
    void tiltBeyondTheLimitDoesNotPair() {
        double a = Math.toRadians(30);
        var tilted = new ContactPairing.Pad(0, 0, 0, -Math.cos(a), Math.sin(a), 0);
        assertArrayEquals(new int[] {-1, -1}, ContactPairing.pair(List.of(east(0), tilted), none(2)));
        double b = Math.toRadians(20);
        var slight = new ContactPairing.Pad(0, 0, 0, -Math.cos(b), Math.sin(b), 0);
        assertArrayEquals(new int[] {1, 0}, ContactPairing.pair(List.of(east(0), slight), none(2)));
    }

    @Test
    void gapJoinsWithinJoinAndHoldsUntilBreak() {
        var pads = List.of(east(0), west(0.4));
        assertArrayEquals(new int[] {-1, -1}, ContactPairing.pair(pads, none(2)));
        assertArrayEquals(new int[] {1, 0}, ContactPairing.pair(pads, new int[] {1, 0}));
        assertArrayEquals(new int[] {-1, -1}, ContactPairing.pair(List.of(east(0), west(0.6)), new int[] {1, 0}));
    }

    @Test
    void eachPadTakesOnlyTheNearest() {
        // pad 0 faces east; pads 1 and 2 face west, 2 is nearer
        int[] got = ContactPairing.pair(List.of(east(0), west(0.3), west(0.1)), none(3));
        assertArrayEquals(new int[] {2, -1, 0}, got);
    }

    @Test
    void padsAcrossACellBorderStillPair() {
        // 0.49 and 0.51 sit in different BREAK-sized cells; a held pair at 0.45 apart spans two
        assertArrayEquals(new int[] {1, 0}, ContactPairing.pair(List.of(east(0.49), west(0.51)), none(2)));
        assertArrayEquals(new int[] {1, 0}, ContactPairing.pair(List.of(east(-0.2), west(0.25)), new int[] {1, 0}));
        assertArrayEquals(new int[] {-1, -1}, ContactPairing.pair(List.of(east(-1e6), west(1e6)), none(2)));
    }
}
