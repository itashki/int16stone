package com.int16stone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SynthTest {
    private static final int FRAMES = 1024;

    private static Synth.Source source() {
        Synth.Source s = new Synth.Source();
        s.left = s.right = 1;
        return s;
    }

    /** Renders {@code seconds} and gives the left channel. */
    private static float[] render(Synth synth, double seconds) {
        int blocks = (int) Math.ceil(seconds * Synth.RATE / FRAMES);
        float[] out = new float[blocks * FRAMES];
        short[] buf = new short[FRAMES * 2];
        for (int b = 0; b < blocks; b++) {
            synth.render(buf, FRAMES, 1);
            for (int i = 0; i < FRAMES; i++) out[b * FRAMES + i] = buf[2 * i] / 32767f;
        }
        return out;
    }

    /** The fundamental between 50 Hz and 2 kHz: the shortest lag whose autocorrelation comes near the best (so a sub-octave does not win). */
    private static double pitch(float[] x, int from, int len) {
        int lo = Synth.RATE / 2000, hi = Synth.RATE / 50;
        double[] c = new double[hi + 1];
        double max = 0;
        for (int lag = lo; lag <= hi; lag++) {
            for (int i = from; i < from + len; i++) c[lag] += x[i] * x[i + lag];
            max = Math.max(max, c[lag]);
        }
        for (int lag = lo + 1; lag < hi; lag++) {
            if (c[lag] >= 0.85 * max && c[lag] >= c[lag - 1] && c[lag] >= c[lag + 1]) return (double) Synth.RATE / lag;
        }
        return 0;
    }

    @Test
    void everyInstrumentSoundsAndStaysInRange() {
        for (Instrument in : Instrument.values()) {
            Synth synth = new Synth();
            synth.noteOn(source(), in, new Instrument.Note(60, 15, false, false, 0));
            float[] x = render(synth, 0.3);
            float peak = 0;
            for (float v : x) {
                assertTrue(Float.isFinite(v), in.id);
                peak = Math.max(peak, Math.abs(v));
            }
            assertTrue(peak > 0.05, in.id + " is too quiet: " + peak);
            assertTrue(peak <= 1, in.id);
        }
    }

    @Test
    void notesSoundAtTheirPitch() {
        for (Instrument in : new Instrument[] {Instrument.FLUTE, Instrument.ORGAN, Instrument.PIANO, Instrument.SYNTH_LEAD, Instrument.STRINGS, Instrument.BRASS}) {
            Synth synth = new Synth();
            synth.noteOn(source(), in, new Instrument.Note(69, 15, false, false, 0));
            float[] x = render(synth, 0.4);
            double hz = pitch(x, Synth.RATE / 5, 4096);
            assertEquals(440, hz, 440 * 0.03, in.id);
        }
    }

    @Test
    void aNoteOffEndsASustainedNote() {
        Synth synth = new Synth();
        Synth.Source s = source();
        synth.noteOn(s, Instrument.ORGAN, new Instrument.Note(60, 15, false, false, 0));
        render(synth, 1);
        assertEquals(1, synth.voiceCount(), "an organ holds while the note does");
        synth.noteOff(s);
        render(synth, 0.5);
        assertEquals(0, synth.voiceCount());
        assertEquals(0, s.level);
    }

    @Test
    void aNewNoteEndsTheLastButDrumsRingOn() {
        Synth synth = new Synth();
        Synth.Source s = source();
        synth.noteOn(s, Instrument.STRINGS, new Instrument.Note(60, 15, false, false, 0));
        synth.noteOn(s, Instrument.STRINGS, new Instrument.Note(64, 15, false, false, 0));
        render(synth, 3);
        assertEquals(1, synth.voiceCount());

        Synth drums = new Synth();
        Synth.Source d = source();
        drums.noteOn(d, Instrument.CRASH_CYMBAL, new Instrument.Note(60, 15, false, false, 0));
        render(drums, 0.1);
        drums.noteOn(d, Instrument.CRASH_CYMBAL, new Instrument.Note(60, 15, false, false, 0));
        render(drums, 0.1);
        assertEquals(2, drums.voiceCount(), "the first crash still rings");
    }

    @Test
    void percussiveNotesDieAway() {
        Synth synth = new Synth();
        synth.noteOn(source(), Instrument.HI_HAT, new Instrument.Note(60, 15, false, false, 0));
        synth.noteOn(source(), Instrument.HARP, new Instrument.Note(60, 15, false, false, 0));
        render(synth, 12);
        assertEquals(0, synth.voiceCount());
    }

    @Test
    void theMouthFollowsTheSound() {
        Synth synth = new Synth();
        Synth.Source s = source();
        synth.noteOn(s, Instrument.PIANO, new Instrument.Note(72, 15, false, false, 0));
        render(synth, 0.05);
        float early = s.level;
        render(synth, 2);
        assertTrue(early > 0.3, "open while it strikes: " + early);
        assertTrue(s.level < early, "closing as it fades");
        assertEquals(72, s.pitch);
    }

    @Test
    void theVoiceCountIsCapped() {
        Synth synth = new Synth();
        for (int i = 0; i < Synth.MAX_VOICES + 20; i++) synth.noteOn(source(), Instrument.ORGAN, new Instrument.Note(60, 15, false, false, 0));
        render(synth, 0.05);
        assertEquals(Synth.MAX_VOICES, synth.voiceCount());
    }

    @Test
    void theLimiterBendsLoudPeaksUnderOne() {
        assertEquals(0.3f, Synth.limit(0.3f));
        assertTrue(Synth.limit(5f) <= 1);
        assertTrue(Synth.limit(5f) > Synth.limit(1f));
        assertEquals(-Synth.limit(2f), Synth.limit(-2f));
    }
}
