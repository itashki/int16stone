package com.int16stone;

/**
 * The 16 instrument blocks and the note format their pin reads. Pure, unit-tested.
 *
 * <p>A note is one int16 signal, read as 16 bits:
 * <pre>
 *   bits 0-6   pitch, a MIDI note number (60 = middle C); 0 is silence (note off)
 *   bits 7-10  volume, 0-15 (played at (volume + 1) / 16)
 *   bit  11    late: start one game tick after the step, half a redstone tick
 *   bit  12    retrigger: flip it to play the same note again on the next step
 *   bits 13-15 variant, for the drums (hi-hat: 0 closed, 1 open, 2 pedal; snare: 0 snare, 1 clap, 2 rim;
 *              crash cymbal: 0 crash, 1 ride)
 * </pre>
 * A change of the signal to a note with a pitch starts that note; a change to silence (or no signal) ends it. The
 * drums tune with pitch: 60 is their own sound, each step away a semitone.
 */
public enum Instrument {
    KICK_DRUM("kick_drum", true),
    SNARE_DRUM("snare_drum", true),
    HI_HAT("hi_hat", true),
    CRASH_CYMBAL("crash_cymbal", true),
    SYNTH_BASS("synth_bass", false),
    BASS_GUITAR("bass_guitar", false),
    PIANO("piano", false),
    ORGAN("organ", false),
    BELLS("bells", false),
    STRINGS("strings", false),
    HARP("harp", false),
    FLUTE("flute", false),
    BRASS("brass", false),
    SYNTH_LEAD("synth_lead", false),
    ELECTRIC_GUITAR("electric_guitar", false),
    CHOIR("choir", false);

    /** The registry id of the block. */
    public final String id;
    /** A drum: pitch tunes its one sound, and a new note does not end the last one (it rings out), except on the hi-hat. */
    public final boolean drum;

    Instrument(String id, boolean drum) {
        this.id = id;
        this.drum = drum;
    }

    public static final int PITCH_BITS = 0x7f, VOLUME_SHIFT = 7, LATE = 1 << 11, RETRIGGER = 1 << 12, VARIANT_SHIFT = 13;
    /** The pitch the drums sound like themselves at. */
    public static final int DRUM_PITCH = 60;

    /** A decoded note signal. {@code pitch} 0 is silence. */
    public record Note(int pitch, int volume, boolean late, boolean retrigger, int variant) {
        public boolean silent() {
            return pitch == 0;
        }

        /** The loudness, (volume + 1) / 16. */
        public float gain() {
            return (volume + 1) / 16f;
        }
    }

    /** The note a signal carries; no signal ({@link SignalNetwork#NONE}) is silence. */
    public static Note decode(int signal) {
        if (signal == SignalNetwork.NONE) return new Note(0, 0, false, false, 0);
        int v = signal & 0xffff;
        return new Note(v & PITCH_BITS, v >> VOLUME_SHIFT & 15, (v & LATE) != 0, (v & RETRIGGER) != 0, v >> VARIANT_SHIFT & 7);
    }

    /** The int16 signal for a note: the inverse of {@link #decode}. */
    public static int encode(int pitch, int volume, boolean late, boolean retrigger, int variant) {
        int v = (pitch & PITCH_BITS) | (volume & 15) << VOLUME_SHIFT | (late ? LATE : 0) | (retrigger ? RETRIGGER : 0)
                | (variant & 7) << VARIANT_SHIFT;
        return (short) v;
    }

    /** The frequency of MIDI note {@code pitch} in Hz (equal temperament, A4 = 440). */
    public static double frequency(double pitch) {
        return 440 * Math.pow(2, (pitch - 69) / 12);
    }

    /**
     * How far the mouth opens for a note sounding at {@code level} (0-1, the note's loudness now): 0 shut, 1 wide.
     * Louder opens wider, and so does a higher note: the lowest notes open it to a third of what the highest do.
     */
    public static float openness(int pitch, float level) {
        float high = Math.max(0, Math.min(1, (pitch - 24) / 72f));
        return Math.max(0, Math.min(1, level * (0.35f + 0.65f * high)));
    }

    public static Instrument byId(String id) {
        for (Instrument i : values()) if (i.id.equals(id)) return i;
        return null;
    }
}
