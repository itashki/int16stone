package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InstrumentTest {
    @Test
    void encodeAndDecodeAgree() {
        for (int pitch : new int[] {1, 60, 127})
            for (int volume : new int[] {0, 7, 15})
                for (int variant = 0; variant < 8; variant++) {
                    int s = Instrument.encode(pitch, volume, variant % 2 == 0, variant > 3, variant);
                    assertTrue(s >= SignalNetwork.MIN_SIGNAL && s <= SignalNetwork.MAX_SIGNAL, "fits int16");
                    assertEquals(new Instrument.Note(pitch, volume, variant % 2 == 0, variant > 3, variant), Instrument.decode(s));
                }
    }

    @Test
    void theBitsAreWhereTheTooltipSays() {
        Instrument.Note n = Instrument.decode(60 | 15 << 7 | 1 << 11 | 1 << 12 | 2 << 13);
        assertEquals(new Instrument.Note(60, 15, true, true, 2), n);
        // a variant of 4 or more sets bit 15: a negative signal is still a note
        assertEquals(new Instrument.Note(64, 0, false, false, 5), Instrument.decode((short) (64 | 5 << 13)));
    }

    @Test
    void zeroAndNoSignalAreSilence() {
        assertTrue(Instrument.decode(0).silent());
        assertTrue(Instrument.decode(SignalNetwork.NONE).silent());
        assertTrue(Instrument.decode(15 << 7).silent()); // a volume without a pitch
        assertFalse(Instrument.decode(1).silent());
    }

    @Test
    void gainRunsFromASixteenthToFull() {
        assertEquals(1 / 16f, Instrument.decode(60).gain());
        assertEquals(1f, Instrument.decode(60 | 15 << 7).gain());
    }

    @Test
    void frequencyIsEqualTemperament() {
        assertEquals(440, Instrument.frequency(69), 1e-9);
        assertEquals(261.626, Instrument.frequency(60), 1e-3);
        assertEquals(880, Instrument.frequency(81), 1e-9);
    }

    @Test
    void theMouthOpensWiderForLouderAndHigherNotes() {
        assertEquals(0, Instrument.openness(60, 0));
        assertTrue(Instrument.openness(60, 1) > Instrument.openness(60, 0.5f));
        assertTrue(Instrument.openness(96, 1) > Instrument.openness(36, 1));
        assertEquals(1, Instrument.openness(127, 1));
        assertTrue(Instrument.openness(0, 1) > 0, "even the lowest note opens it a little");
    }

    @Test
    void idsAreUnique() {
        for (Instrument i : Instrument.values()) assertEquals(i, Instrument.byId(i.id));
        assertEquals(16, Instrument.values().length);
    }
}
