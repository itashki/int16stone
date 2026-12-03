package com.int16stone;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The instruments' sound, synthesised sample by sample (FM operators in the manner of an OPL chip, band-limited
 * oscillators, filtered noise), and a mixer of the voices. Pure (no Minecraft classes), unit-tested; the client feeds
 * its output to OpenAL ({@code client/MusicOutput}).
 *
 * <p>Threads: the game thread queues notes ({@link #noteOn}, {@link #noteOff}, {@link #forget}) and sets each
 * {@link Source}'s gains; the audio thread calls {@link #render}, which applies the queue first.
 */
public final class Synth {
    public static final int RATE = 44100;
    /** At most this many voices sound at once; past it the quietest goes. */
    public static final int MAX_VOICES = 96;
    /** The mix's gain before the limiter: a full band (16 notes at full volume) stays mostly under it. */
    static final float HEADROOM = 0.22f;
    private static final double TAU = Math.PI * 2;

    /** Where a block's notes go: its gains toward each ear (game thread), and what it is sounding now (audio thread). */
    public static final class Source {
        public volatile float left, right;
        /** The loudness of its newest voice now, 0-1, and that voice's pitch: the mouth opens by these. */
        public volatile float level;
        public volatile int pitch;
        Voice current;
    }

    private final ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
    private final List<Voice> voices = new ArrayList<>();
    private float[] mixL = new float[0], mixR = new float[0];
    private static final float[] NORM = new float[Instrument.values().length];

    static {
        // each instrument's loudest moment at middle C becomes the same peak, then MIX sets the balance between them
        for (Instrument in : Instrument.values()) {
            Voice v = new Voice(in, 60, 1, 0, 1);
            float peak = 1e-6f;
            for (int i = 0; i < RATE / 2; i++) peak = Math.max(peak, Math.abs(v.next()));
            NORM[in.ordinal()] = 1 / peak;
        }
    }

    // the balance of the instruments in a mix, in Instrument order
    private static final float[] MIX = {0.9f, 0.7f, 0.35f, 0.4f, 0.6f, 0.6f, 0.55f, 0.4f, 0.4f, 0.4f, 0.5f, 0.45f, 0.45f, 0.4f, 0.4f, 0.45f};

    /** Starts a note on a source; the source's last note ends, unless it is a drum other than the hi-hat (those ring out). */
    public void noteOn(Source source, Instrument instrument, Instrument.Note note) {
        queue.add(() -> {
            Voice last = source.current;
            if (last != null && (!instrument.drum || instrument == Instrument.HI_HAT)) last.release(instrument == Instrument.HI_HAT ? 0.015 : -1);
            Voice v = new Voice(instrument, note.pitch(), note.gain(), note.variant(), NORM[instrument.ordinal()] * MIX[instrument.ordinal()]);
            v.source = source;
            source.current = v;
            source.pitch = note.pitch();
            if (voices.size() >= MAX_VOICES) dropQuietest();
            voices.add(v);
        });
    }

    /** Ends the source's note (drums ring out anyway). */
    public void noteOff(Source source) {
        queue.add(() -> {
            Voice v = source.current;
            if (v != null && !v.instrument.drum) v.release(-1);
        });
    }

    /** The source is gone: its voices fade out quickly. */
    public void forget(Source source) {
        queue.add(() -> {
            for (Voice v : voices) if (v.source == source) v.release(0.03);
        });
    }

    /** Fades out everything at once. */
    public void silence() {
        queue.add(() -> {
            for (Voice v : voices) v.release(0.02);
        });
    }

    public int voiceCount() {
        return voices.size();
    }

    private void dropQuietest() {
        int best = 0;
        for (int i = 1; i < voices.size(); i++) if (voices.get(i).level() < voices.get(best).level()) best = i;
        Voice v = voices.remove(best);
        if (v.source != null && v.source.current == v) {
            v.source.current = null;
            v.source.level = 0; // or its mouth would stay open
        }
    }

    /**
     * Mixes {@code frames} stereo frames into {@code out} (interleaved left, right, as 16-bit), at {@code master} gain.
     * The sum is soft-limited so a loud chord bends instead of clipping.
     */
    public void render(short[] out, int frames, float master) {
        for (Runnable r; (r = queue.poll()) != null; ) r.run();
        if (mixL.length < frames) {
            mixL = new float[frames];
            mixR = new float[frames];
        }
        float[] l = mixL, rr = mixR;
        java.util.Arrays.fill(l, 0, frames, 0);
        java.util.Arrays.fill(rr, 0, frames, 0);
        for (int k = voices.size() - 1; k >= 0; k--) {
            Voice v = voices.get(k);
            Source s = v.source;
            float gl = s == null ? 0.7f : s.left, gr = s == null ? 0.7f : s.right;
            for (int i = 0; i < frames; i++) {
                float x = v.next();
                l[i] += x * gl;
                rr[i] += x * gr;
            }
            if (s != null && s.current == v) s.level = v.level() * v.volume;
            if (v.done()) {
                voices.remove(k);
                if (s != null && s.current == v) {
                    s.current = null;
                    s.level = 0;
                }
            }
        }
        float g = master * HEADROOM;
        for (int i = 0; i < frames; i++) {
            out[2 * i] = toShort(limit(l[i] * g));
            out[2 * i + 1] = toShort(limit(rr[i] * g));
        }
    }

    /** Linear below 0.6, then bends toward 1. */
    static float limit(float x) {
        float a = Math.abs(x);
        if (a <= 0.6f) return x;
        float y = 0.6f + 0.4f * (float) Math.tanh((a - 0.6f) / 0.4f);
        return Math.copySign(y, x);
    }

    private static short toShort(float x) {
        return (short) Math.round(Math.max(-1, Math.min(1, x)) * 32767);
    }

    // ---- a voice ---------------------------------------------------------------------------------------------------

    /** One note of one instrument. {@link #next} gives its samples; it is done once it has faded away. */
    static final class Voice {
        final Instrument instrument;
        final int variant;
        final float gain; // the note's volume times the instrument's mix level
        final float volume; // the note's volume, 1/16 to 1
        final double f; // its frequency in Hz (drums: the tuning factor times their own frequencies)
        final double k; // a drum's tuning factor, 2^((pitch - 60) / 12)
        Source source;
        private int n; // samples played
        private double env = 1; // the instrument's own envelope now
        private double rel = 1; // the release fade, 1 until released
        private double relStep = 1; // what rel is multiplied by each sample once released
        private double relTime = Double.MAX_VALUE; // the release's time constant in seconds
        private boolean released;
        private final double[] ph = new double[8]; // oscillator phases, in cycles
        private double fb; // the last output of a feedback operator
        private double lp1, lp2; // one-pole filter states
        private final Biquad[] bq = new Biquad[3];
        private int seed;

        Voice(Instrument instrument, int pitch, float volume, int variant, float mix) {
            this.instrument = instrument;
            this.variant = variant;
            this.gain = volume * mix;
            this.volume = volume;
            this.k = Math.max(0.25, Math.min(4, Math.pow(2, (pitch - Instrument.DRUM_PITCH) / 12.0)));
            this.f = Instrument.frequency(pitch);
            this.seed = 0x9e3779b9 ^ pitch * 7919 ^ instrument.ordinal() * 104729;
            for (int i = 0; i < ph.length; i++) ph[i] = (i * 0.137) % 1; // drum clusters start out of phase
            switch (instrument) {
                case SNARE_DRUM -> {
                    bq[0] = variant == 1 ? Biquad.bandpass(1100 * k, 1.2) : Biquad.highpass(1800 * k, 0.7);
                }
                case HI_HAT -> bq[0] = Biquad.highpass(Math.min(15000, 7000 * k), 0.8);
                case CRASH_CYMBAL -> bq[0] = Biquad.highpass(Math.min(12000, 4000 * k), 0.7);
                case FLUTE -> bq[0] = Biquad.bandpass(Math.min(15000, 2 * f), 2);
                case CHOIR -> {
                    // the vowel "ah": three formants
                    bq[0] = Biquad.bandpass(800, 5);
                    bq[1] = Biquad.bandpass(1150, 7);
                    bq[2] = Biquad.bandpass(2900, 9);
                }
                default -> {}
            }
        }

        /** Begins the fade-out, over a time constant of {@code seconds} (-1: the instrument's own release). */
        void release(double seconds) {
            double r = seconds > 0 ? seconds : releaseTime();
            if (released && r >= relTime) return; // already fading faster
            released = true;
            relTime = r;
            relStep = Math.exp(-1 / (r * RATE));
        }

        private double releaseTime() {
            return switch (instrument) {
                case STRINGS, CHOIR -> 0.25;
                case BELLS -> 0.4;
                case PIANO, HARP -> 0.18;
                case ORGAN -> 0.03;
                default -> 0.07;
            };
        }

        /** Its loudness now, 0-1 (before the note's volume). */
        float level() {
            return (float) Math.min(1, env * rel);
        }

        boolean done() {
            return n > RATE / 50 && env * rel < 1e-3 || n > RATE * 60; // 60 dB down
        }

        float next() {
            double t = (double) n / RATE;
            double x = sample(t);
            n++;
            if (released) rel *= relStep;
            return (float) (x * rel * gain);
        }

        // ---- building blocks ----

        private double noise() {
            seed ^= seed << 13;
            seed ^= seed >>> 17;
            seed ^= seed << 5;
            return seed / 2147483648.0;
        }

        /** Advances phase {@code i} by {@code hz} and gives the new phase in cycles. */
        private double step(int i, double hz) {
            double p = ph[i] + hz / RATE;
            p -= Math.floor(p);
            ph[i] = p;
            return p;
        }

        private double sine(int i, double hz) {
            return Math.sin(TAU * step(i, hz));
        }

        /** A sine at {@code hz} whose phase is pushed by {@code mod} radians: an FM carrier. */
        private double fm(int i, double hz, double mod) {
            return Math.sin(TAU * step(i, hz) + mod);
        }

        /** A band-limited saw (PolyBLEP), -1..1. */
        private double saw(int i, double hz) {
            double dt = hz / RATE, p = step(i, hz);
            return 2 * p - 1 - blep(p, dt);
        }

        /** A band-limited square, -1..1. */
        private double square(int i, double hz) {
            double dt = hz / RATE, p = step(i, hz), q = (p + 0.5) % 1;
            return (p < 0.5 ? 1 : -1) + blep(p, dt) - blep(q, dt);
        }

        private static double blep(double p, double dt) {
            if (p < dt) {
                double x = p / dt;
                return x + x - x * x - 1;
            }
            if (p > 1 - dt) {
                double x = (p - 1) / dt;
                return x * x + x + x + 1;
            }
            return 0;
        }

        /** Attack ramp, then an exponential fall toward the sustain level. */
        private static double adsr(double t, double attack, double decay, double sustain) {
            if (t < attack) return t / attack;
            return sustain + (1 - sustain) * Math.exp(-(t - attack) / decay);
        }

        /** A vibrato of {@code depth} semitones at 5.5 Hz that fades in after {@code delay} seconds, as a frequency factor. */
        private static double vibrato(double t, double delay, double depth) {
            if (t < delay) return 1;
            double fade = Math.min(1, (t - delay) / 0.4);
            return Math.pow(2, depth * fade * Math.sin(TAU * 5.5 * t) / 12);
        }

        private double lowpass1(double x, double hz) {
            double a = 1 - Math.exp(-TAU * Math.min(hz, RATE * 0.45) / RATE);
            lp1 += a * (x - lp1);
            return lp1;
        }

        /** A cluster of six square waves at inharmonic ratios: the metal of hi-hats and cymbals. */
        private double metal(double base) {
            double[] r = {1, 1.4471, 1.6170, 1.9265, 2.5028, 2.6637};
            double s = 0;
            for (int i = 0; i < r.length; i++) s += step(i, base * r[i]) < 0.5 ? 1 : -1;
            return s / 6;
        }

        // ---- the instruments ----

        private double sample(double t) {
            return switch (instrument) {
                case KICK_DRUM -> {
                    env = Math.exp(-t / 0.22);
                    double hz = 48 * k * (1 + 2.5 * Math.exp(-t / 0.035));
                    yield Math.sin(TAU * step(0, hz)) * env + noise() * Math.exp(-t / 0.003) * 0.4;
                }
                case SNARE_DRUM -> switch (variant) {
                    case 1 -> { // clap: three quick bursts and a tail
                        double burst = t < 0.03 ? Math.exp(-(t % 0.01) / 0.003) : 0;
                        env = Math.max(burst, Math.exp(-t / 0.11) * (t >= 0.02 ? 0.8 : 0));
                        yield bq[0].run(noise()) * env * 2;
                    }
                    case 2 -> { // rim: a hard click
                        env = Math.exp(-t / 0.012);
                        yield (Math.sin(TAU * step(0, 1700 * k)) * 0.6 + noise() * Math.exp(-t / 0.004)) * env;
                    }
                    default -> {
                        env = Math.max(Math.exp(-t / 0.06), Math.exp(-t / 0.13) * 0.8);
                        double tone = Math.sin(TAU * step(0, 185 * k * (1 + 0.4 * Math.exp(-t / 0.01)))) * Math.exp(-t / 0.06);
                        yield tone * 0.6 + bq[0].run(noise()) * Math.exp(-t / 0.13) * 0.9;
                    }
                };
                case HI_HAT -> {
                    double decay = variant == 1 ? 0.32 : variant == 2 ? 0.02 : 0.045;
                    env = Math.exp(-t / decay);
                    yield bq[0].run(metal(330 * k) * 0.6 + noise() * 0.5) * env;
                }
                case CRASH_CYMBAL -> {
                    boolean ride = variant == 1;
                    env = Math.exp(-t / (ride ? 0.7 : 1.3)) * (t < 0.002 ? t / 0.002 : 1);
                    double s = bq[0].run(metal(ride ? 420 * k : 300 * k) * 0.5 + noise() * (ride ? 0.3 : 0.7)) * env;
                    if (ride) s += Math.sin(TAU * step(6, 3200 * k)) * Math.exp(-t / 0.25) * 0.15; // the bell's ping
                    yield s;
                }
                case SYNTH_BASS -> {
                    env = adsr(t, 0.003, 0.25, 0.55);
                    double mod = Math.sin(TAU * step(1, f) + 0.6 * fb);
                    fb = mod;
                    double idx = 1.2 + 3 * Math.exp(-t / 0.07);
                    yield fm(0, f, idx * mod) * env;
                }
                case BASS_GUITAR -> {
                    env = adsr(t, 0.002, 0.9, 0) * (0.8 + 0.2 * Math.exp(-t / 0.05));
                    double idx = 0.5 + 1.8 * Math.exp(-t / 0.04);
                    yield fm(0, f, idx * Math.sin(TAU * step(1, f))) * env;
                }
                case PIANO -> {
                    double decay = 1.6 * Math.pow(2, -(f > 0 ? Math.log(f / 261.6) / Math.log(2) : 0) / 1.5);
                    env = adsr(t, 0.002, Math.max(0.25, decay), 0) * 0.85 + 0.15 * Math.exp(-t / 0.05);
                    double idx = 0.25 + 1.3 * Math.exp(-t / 0.45);
                    double a = fm(0, f, idx * Math.sin(TAU * step(1, f)));
                    double b = fm(2, 2 * f, 0.6 * Math.exp(-t / 0.3) * Math.sin(TAU * step(3, 2 * f)));
                    yield (a + 0.3 * b) * env + noise() * Math.exp(-t / 0.004) * 0.06;
                }
                case ORGAN -> {
                    env = adsr(t, 0.006, 1, 1);
                    double s = sine(0, f * 0.5) * 0.2 + sine(1, f) * 0.8 + sine(2, 2 * f) * 0.5 + sine(3, 3 * f) * 0.3
                            + sine(4, 4 * f) * 0.25 + sine(5, 6 * f) * 0.1;
                    double tremolo = 1 + 0.08 * Math.sin(TAU * 6.3 * t);
                    yield s * env * tremolo + noise() * Math.exp(-t / 0.003) * 0.15;
                }
                case BELLS -> {
                    env = adsr(t, 0.001, 1.1, 0);
                    double idx = 0.3 + 2.4 * Math.exp(-t / 0.35);
                    double a = fm(0, f, idx * Math.sin(TAU * step(1, 3.5 * f)));
                    yield (a + 0.25 * Math.sin(TAU * step(2, 2.76 * f)) * Math.exp(-t / 0.4)) * env;
                }
                case STRINGS -> {
                    env = adsr(t, 0.16, 1, 1);
                    double v = vibrato(t, 0.3, 0.12);
                    double s = saw(0, f * v) + saw(1, f * v * 1.004) + saw(2, f * v * 0.996);
                    yield lowpass1(s / 3, 2.5 * f + 1400) * env;
                }
                case HARP -> {
                    env = adsr(t, 0.001, 0.8, 0);
                    double idx = 0.25 + 2 * Math.exp(-t / 0.025);
                    yield (fm(0, f, idx * Math.sin(TAU * step(1, f))) + 0.2 * Math.sin(TAU * step(2, 2 * f)) * Math.exp(-t / 0.2)) * env;
                }
                case FLUTE -> {
                    env = adsr(t, 0.07, 1, 1) * (1 + 0.15 * Math.exp(-t / 0.06));
                    double v = vibrato(t, 0.25, 0.15);
                    double s = sine(0, f * v) + 0.12 * sine(1, 2 * f * v) + 0.04 * sine(2, 3 * f * v);
                    yield (s + bq[0].run(noise()) * 0.25) * env;
                }
                case BRASS -> {
                    env = adsr(t, 0.05, 0.3, 0.85);
                    double swell = Math.min(1, t / 0.08);
                    double mod = Math.sin(TAU * step(1, f) + 0.5 * fb);
                    fb = mod;
                    yield fm(0, f * vibrato(t, 0.35, 0.08), (0.6 + 2.2 * swell * env) * mod) * env;
                }
                case SYNTH_LEAD -> {
                    env = adsr(t, 0.005, 0.2, 0.85);
                    double v = vibrato(t, 0.25, 0.18);
                    double s = square(0, f * v) * 0.5 + square(1, f * v * 1.003) * 0.5;
                    yield lowpass1(s, 6000) * env;
                }
                case ELECTRIC_GUITAR -> {
                    env = adsr(t, 0.002, 2.2, 0.3);
                    double s = saw(0, f) + 0.5 * saw(1, f * 2.002);
                    double drive = Math.tanh(4 * s);
                    lp2 += (1 - Math.exp(-TAU * 3200.0 / RATE)) * (drive - lp2);
                    yield lp2 * env;
                }
                case CHOIR -> {
                    env = adsr(t, 0.22, 1, 1);
                    double v = vibrato(t, 0.15, 0.1);
                    double s = saw(0, f * v) + saw(1, f * v * 1.006) + saw(2, f * v * 0.994);
                    s /= 3;
                    yield (bq[0].run(s) + 0.5 * bq[1].run(s) + 0.25 * bq[2].run(s)) * env;
                }
            };
        }
    }

    /** A biquad filter (RBJ cookbook). */
    static final class Biquad {
        private final double b0, b1, b2, a1, a2;
        private double x1, x2, y1, y2;

        private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0; this.a1 = a1 / a0; this.a2 = a2 / a0;
        }

        static Biquad bandpass(double hz, double q) {
            double w = TAU * Math.min(hz, RATE * 0.45) / RATE, alpha = Math.sin(w) / (2 * q);
            return new Biquad(alpha, 0, -alpha, 1 + alpha, -2 * Math.cos(w), 1 - alpha);
        }

        static Biquad highpass(double hz, double q) {
            double w = TAU * Math.min(hz, RATE * 0.45) / RATE, alpha = Math.sin(w) / (2 * q), c = Math.cos(w);
            return new Biquad((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha);
        }

        double run(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = x; y2 = y1; y1 = y;
            return y;
        }
    }
}
