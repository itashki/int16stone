package com.int16stone;

import java.util.Arrays;

/**
 * Pure logic of Punch Cards (unit-tested in PunchCardTest): the text format of card files, the Punch Card Reader's
 * playback ({@link Player}) and the Punch Card Writer's recording ({@link Recorder}). A card is a sequence of int16
 * signals, never "no signal".
 */
public final class PunchCard {
    private PunchCard() {}

    /** Game ticks per redstone tick: the writer records once per redstone tick (see {@link SignalClock}) and the reader's period counts them. */
    public static final int REDSTONE_TICK = 2;
    public static final int MAX_PERIOD = SignalNetwork.MAX_SIGNAL;

    /**
     * The signals in a card file: integers separated by whitespace, commas or semicolons; {@code #} starts a comment
     * that runs to the end of its line. Throws IllegalArgumentException on a bad number, one outside int16, or more
     * than {@code maxSteps} values.
     */
    public static short[] parse(String text, int maxSteps) {
        short[] out = new short[16];
        int n = 0, line = 1;
        for (int i = 0; i < text.length(); ) {
            char c = text.charAt(i);
            if (c == '#') {
                while (i < text.length() && text.charAt(i) != '\n') i++;
            } else if (c == '\n') {
                line++;
                i++;
            } else if (Character.isWhitespace(c) || c == ',' || c == ';') {
                i++;
            } else {
                int start = i;
                while (i < text.length() && !Character.isWhitespace(text.charAt(i)) && ",;#".indexOf(text.charAt(i)) < 0) i++;
                String word = text.substring(start, i);
                int v;
                try {
                    v = Integer.parseInt(word);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("line " + line + ": \"" + abbreviate(word) + "\" is not a number");
                }
                if (v < SignalNetwork.MIN_SIGNAL || v > SignalNetwork.MAX_SIGNAL)
                    throw new IllegalArgumentException("line " + line + ": " + v + " is outside " + SignalNetwork.MIN_SIGNAL + ".." + SignalNetwork.MAX_SIGNAL);
                if (n == maxSteps) throw new IllegalArgumentException("more than " + maxSteps + " signals");
                if (n == out.length) out = Arrays.copyOf(out, Math.min(maxSteps, out.length * 2));
                out[n++] = (short) v;
            }
        }
        return Arrays.copyOf(out, n);
    }

    private static String abbreviate(String s) {
        return s.length() > 16 ? s.substring(0, 16) + "..." : s;
    }

    /** Signals to a step: 1 on a Punch Card, one per channel on a Punch Tape. */
    public static final int CARD = 1, TAPE = SignalNetwork.CHANNELS;

    /**
     * A tape file: one step per line, up to 16 signals (channels 0 to 15, missing ones are 0), in the card format's
     * syntax. Lines with nothing but a comment or blanks are skipped. At most {@code maxSteps} steps.
     */
    public static short[] parseTape(String text, int maxSteps) {
        String[] lines = text.split("\n", -1);
        short[] out = new short[0];
        int n = 0;
        for (int l = 0; l < lines.length; l++) {
            short[] step;
            try {
                step = parse(lines[l], TAPE);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(e.getMessage().replaceFirst("^line 1", "line " + (l + 1))
                        .replace("more than " + TAPE + " signals", "line " + (l + 1) + " has more than " + TAPE + " signals"));
            }
            if (step.length == 0) continue;
            if (n == maxSteps) throw new IllegalArgumentException("more than " + maxSteps + " steps");
            if ((n + 1) * TAPE > out.length) out = Arrays.copyOf(out, Math.max(TAPE * 16, out.length * 2));
            System.arraycopy(step, 0, out, n * TAPE, step.length);
            n++;
        }
        return Arrays.copyOf(out, n * TAPE);
    }

    /** The comment line that carries a card's name in its file. */
    static final String NAME = "# name: ";

    /** The name a card file gives in its {@link #NAME} line, else null. */
    public static String name(String text) {
        for (String line : text.split("\n")) {
            line = line.strip();
            if (line.startsWith(NAME.strip())) {
                String n = line.substring(NAME.strip().length()).strip();
                return n.isEmpty() ? null : n;
            }
        }
        return null;
    }

    /** {@link #format(short[])} with a {@link #NAME} line first when {@code name} is not blank. */
    public static String format(short[] values, String name) {
        String body = format(values);
        if (name == null || name.isBlank()) return body;
        return NAME + name.replaceAll("[\\r\\n]", " ").strip() + "\n" + body;
    }

    /** A card file: 16 signals per line, so parse(format(v)) gives v back; for a tape that is one step per line, so parseTape(format(v)) does too. */
    public static String format(short[] values) {
        StringBuilder b = new StringBuilder(values.length * 4);
        for (int i = 0; i < values.length; i++) {
            b.append(values[i]).append(i % 16 == 15 || i == values.length - 1 ? '\n' : ' ');
        }
        return b.toString();
    }

    /**
     * How many of {@code n} signals announced in a packet to read, with {@code readableBytes} bytes left and a limit of
     * {@code max}: refused (IllegalArgumentException) when the bytes cannot hold them or, if {@code strict}, past the
     * limit; else at most {@code max}, and the caller skips the rest.
     */
    public static int keep(int n, int readableBytes, int max, boolean strict) {
        if (n < 0 || n * 2L > readableBytes) throw new IllegalArgumentException("Punch card of " + n + " signals is cut short");
        if (strict && n > max) throw new IllegalArgumentException("Punch card of " + n + " signals is over the limit of " + max);
        return Math.min(n, max);
    }

    /** A pin is high when it carries a signal above 0. */
    public static boolean high(int signal) {
        return signal != SignalNetwork.NONE && signal > 0;
    }

    /**
     * The Reader's playback. Start (GUI or a rising Start pin) plays from the first signal; Stop (GUI or a rising Stop
     * pin) ends playback; Pause from the GUI holds until Resume, and the Pause pin holds while it is high. Each step
     * lasts {@code period} redstone ticks. Playing or paused, it outputs the current signal; stopped or finished, no
     * signal. At the end it starts over when {@link #loop} is on, else finishes.
     */
    public static final class Player {
        public enum Mode { STOPPED, PLAYING, FINISHED }

        public Mode mode = Mode.STOPPED;
        public boolean held; // paused from the GUI
        public boolean loop;
        public int pos, wait; // the current signal, and game ticks left on it
        private boolean startPin, stopPin;

        /** Plays a card of {@code length} signals from its start; an empty card does nothing. */
        public void start(int length, int period) {
            if (length <= 0) return;
            mode = Mode.PLAYING;
            held = false;
            pos = 0;
            wait = period * REDSTONE_TICK;
        }

        public void stop() {
            mode = Mode.STOPPED;
            held = false;
            pos = 0;
        }

        public void pause() {
            if (mode == Mode.PLAYING) held = true;
        }

        public void resume() {
            held = false;
        }

        /** Remembers the pins' levels without acting on them, so a pin already high when a card loads is no edge. */
        public void seePins(boolean start, boolean stop) {
            startPin = start;
            stopPin = stop;
        }

        /** One game tick with the pins as they are now and a card of {@code length} signals. Returns whether the output may have changed. */
        public boolean tick(boolean start, boolean stop, boolean pause, int period, int length) {
            Mode m = mode;
            int p = pos;
            if (start && !startPin) start(length, period);
            if (stop && !stopPin) stop();
            startPin = start;
            stopPin = stop;
            if (mode == Mode.PLAYING && pos >= length) stop(); // the card got shorter
            int step = period * REDSTONE_TICK;
            if (mode == Mode.PLAYING && !held && !pause) {
                wait = Math.min(wait, step) - 1; // a shorter period takes effect at once
                if (wait <= 0) {
                    wait = step;
                    if (++pos >= length) {
                        pos = 0;
                        if (!loop) mode = Mode.FINISHED;
                    }
                }
            }
            return m != mode || p != pos;
        }

        public boolean paused(boolean pausePin) {
            return mode == Mode.PLAYING && (held || pausePin);
        }

        /** What the output post carries on {@code channel}, for signals {@code width} to a step (a card 1, every channel the same; a tape 16, one per channel). */
        public int output(short[] values, int width, int channel) {
            int i = pos * width + (width == 1 ? 0 : channel);
            return mode == Mode.PLAYING && i < values.length ? values[i] : SignalNetwork.NONE;
        }
    }

    /**
     * The Writer's recording. Start (GUI or a rising Start pin) clears the card and records; Resume records on after
     * what the card holds; Pause stops recording, and the Pause pin holds it while high. While recording it appends
     * the input on every {@link #tick}, which the writer runs once per redstone tick (no signal records 0), and stops
     * when the card is full.
     */
    public static final class Recorder {
        public boolean recording;
        private boolean startPin;
        private short[] buf = new short[0];
        private int size;

        /** Loads what a card holds, stopped. */
        public void load(short[] values) {
            buf = values.clone();
            size = values.length;
            recording = false;
        }

        public void start() {
            size = 0;
            recording = true;
        }

        public void resume() {
            recording = true;
        }

        public void pause() {
            recording = false;
        }

        public void seePin(boolean start) {
            startPin = start;
        }

        public int size() {
            return size;
        }

        public short[] values() {
            return Arrays.copyOf(buf, size);
        }

        /**
         * One redstone tick, recording {@code input} as one step (one signal on a card, 16 on a tape; no signal records 0)
         * onto at most {@code maxValues} signals. Returns whether the recorded signals changed.
         */
        public boolean tick(boolean start, boolean pause, int[] input, int maxValues) {
            boolean changed = false;
            if (start && !startPin) {
                changed = size > 0;
                start();
            }
            startPin = start;
            if (!recording || pause) return changed;
            int w = input.length;
            if (size + w > maxValues) {
                recording = false;
                return changed;
            }
            if (size + w > buf.length) buf = Arrays.copyOf(buf, Math.min(maxValues, Math.max(64, buf.length * 2)));
            for (int v : input) buf[size++] = (short) (v == SignalNetwork.NONE ? 0 : v);
            if (size + w > maxValues) recording = false;
            return true;
        }
    }
}
