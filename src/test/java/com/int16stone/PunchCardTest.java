package com.int16stone;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PunchCardTest {
    private static final int NONE = SignalNetwork.NONE;

    @Test
    void parsesNumbersCommentsAndSeparators() {
        assertArrayEquals(new short[] {1, -2, 32767, -32768, 5},
                PunchCard.parse("1, -2;32767\n# a comment 99\n-32768\t5 # end", 100));
        assertArrayEquals(new short[0], PunchCard.parse("  \n# nothing\n", 100));
    }

    @Test
    void refusesBadInput() {
        assertThrows(IllegalArgumentException.class, () -> PunchCard.parse("1 x 2", 100));
        assertThrows(IllegalArgumentException.class, () -> PunchCard.parse("32768", 100));
        assertThrows(IllegalArgumentException.class, () -> PunchCard.parse("1 2 3", 2));
        assertEquals(2, PunchCard.parse("1 2", 2).length);
    }

    @Test
    void nameRoundTrips() {
        short[] v = {1, -2, 3};
        String text = PunchCard.format(v, "My card");
        assertEquals("My card", PunchCard.name(text));
        assertArrayEquals(v, PunchCard.parse(text, 100));
        assertArrayEquals(new short[] {1, -2, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
                PunchCard.parseTape(PunchCard.format(v, "Tape"), 10));
        assertEquals(PunchCard.format(v), PunchCard.format(v, " "));
        assertEquals("a b", PunchCard.name(PunchCard.format(v, "a\nb")));
        assertNull(PunchCard.name("1 2 # name: no\n# other\n"));
        assertNull(PunchCard.name("# name:   \n1"));
    }

    @Test
    void formatRoundTrips() {
        short[] v = new short[40];
        for (int i = 0; i < v.length; i++) v[i] = (short) (i * 1000 - 20000);
        assertArrayEquals(v, PunchCard.parse(PunchCard.format(v), 100));
        assertEquals("", PunchCard.format(new short[0]));
    }

    @Test
    void readerPlaysOneSignalPerPeriod() {
        short[] card = {10, 20, 30};
        PunchCard.Player p = new PunchCard.Player();
        assertEquals(NONE, p.output(card, 1, 0));
        p.tick(true, false, false, 1, card.length); // rising Start
        assertEquals(10, p.output(card, 1, 0));
        p.tick(true, false, false, 1, card.length); // period 1 = 2 game ticks
        assertEquals(20, p.output(card, 1, 0));
        p.tick(false, false, false, 1, card.length);
        assertEquals(20, p.output(card, 1, 0));
        p.tick(false, false, false, 1, card.length);
        assertEquals(30, p.output(card, 1, 0));
        p.tick(false, false, false, 1, card.length);
        p.tick(false, false, false, 1, card.length);
        assertEquals(PunchCard.Player.Mode.FINISHED, p.mode);
        assertEquals(NONE, p.output(card, 1, 0));
    }

    @Test
    void startPinActsOnlyOnItsRisingEdge() {
        short[] card = {1, 2};
        PunchCard.Player p = new PunchCard.Player();
        p.seePins(true, false); // already high when loaded
        p.tick(true, false, false, 1, card.length);
        assertEquals(PunchCard.Player.Mode.STOPPED, p.mode);
        p.tick(false, false, false, 1, card.length);
        p.tick(true, false, false, 1, card.length);
        assertEquals(PunchCard.Player.Mode.PLAYING, p.mode);
    }

    @Test
    void pauseHoldsAndStopEnds() {
        short[] card = {1, 2, 3};
        PunchCard.Player p = new PunchCard.Player();
        p.start(card.length, 1);
        for (int i = 0; i < 10; i++) p.tick(false, false, true, 1, card.length); // Pause pin high
        assertEquals(1, p.output(card, 1, 0));
        assertTrue(p.paused(true));
        p.pause(); // from the GUI
        for (int i = 0; i < 10; i++) p.tick(false, false, false, 1, card.length);
        assertEquals(1, p.output(card, 1, 0));
        p.resume();
        p.tick(false, false, false, 1, card.length);
        p.tick(false, false, false, 1, card.length);
        assertEquals(2, p.output(card, 1, 0));
        p.tick(false, true, false, 1, card.length); // rising Stop
        assertEquals(PunchCard.Player.Mode.STOPPED, p.mode);
        assertEquals(NONE, p.output(card, 1, 0));
    }

    @Test
    void loopStartsOver() {
        short[] card = {7, 8};
        PunchCard.Player p = new PunchCard.Player();
        p.loop = true;
        p.start(card.length, 2); // 4 game ticks per signal
        for (int i = 0; i < 8; i++) p.tick(false, false, false, 2, card.length);
        assertEquals(PunchCard.Player.Mode.PLAYING, p.mode);
        assertEquals(7, p.output(card, 1, 0));
    }

    @Test
    void emptyCardDoesNotPlay() {
        PunchCard.Player p = new PunchCard.Player();
        p.start(0, 1);
        assertEquals(PunchCard.Player.Mode.STOPPED, p.mode);
    }

    @Test
    void writerRecordsOncePerRedstoneTick() {
        PunchCard.Recorder r = new PunchCard.Recorder();
        r.load(new short[] {9});
        r.resume();
        for (int i = 0; i < 2; i++) r.tick(false, false, new int[] {i == 0 ? NONE : 2}, 100); // one call per redstone tick
        assertArrayEquals(new short[] {9, 0, 2}, r.values()); // no signal records 0
        r.tick(true, false, new int[] {5}, 100); // rising Start clears
        assertArrayEquals(new short[] {5}, r.values());
        r.tick(true, true, new int[] {6}, 100); // Pause pin holds
        r.tick(true, true, new int[] {6}, 100);
        assertArrayEquals(new short[] {5}, r.values());
        r.pause();
        r.tick(false, false, new int[] {7}, 100);
        assertArrayEquals(new short[] {5}, r.values());
    }

    @Test
    void writerStopsWhenFull() {
        PunchCard.Recorder r = new PunchCard.Recorder();
        r.start();
        for (int i = 0; i < 20; i++) r.tick(false, false, new int[] {1}, 3);
        assertEquals(3, r.size());
        assertFalse(r.recording);
    }

    @Test
    void packetLengthIsCheckedBeforeAllocating() {
        assertEquals(3, PunchCard.keep(3, 6, 10, true));
        assertEquals(10, PunchCard.keep(12, 24, 10, false)); // an item past the limit is cut
        assertThrows(IllegalArgumentException.class, () -> PunchCard.keep(11, 22, 10, true)); // an upload past it is refused
        assertThrows(IllegalArgumentException.class, () -> PunchCard.keep(Integer.MAX_VALUE, 2, 10, false)); // more than arrived
        assertThrows(IllegalArgumentException.class, () -> PunchCard.keep(-1, 2, 10, false));
    }

    @Test
    void tapeParsesOneStepPerLine() {
        short[] t = PunchCard.parseTape("1 2 3\n# skipped\n\n0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 -5 # last channel\n", 10);
        assertEquals(2 * 16, t.length);
        assertEquals(3, t[2]);
        assertEquals(0, t[3]); // missing channels are 0
        assertEquals(-5, t[31]);
        assertThrows(IllegalArgumentException.class, () -> PunchCard.parseTape("1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17", 10));
        assertThrows(IllegalArgumentException.class, () -> PunchCard.parseTape("1\n2\n3", 2));
        short[] v = new short[48];
        for (int i = 0; i < v.length; i++) v[i] = (short) (i - 20);
        assertArrayEquals(v, PunchCard.parseTape(PunchCard.format(v), 10));
    }

    @Test
    void tapeRecordsAndPlaysEveryChannel() {
        PunchCard.Recorder r = new PunchCard.Recorder();
        r.start();
        int[] in = new int[16];
        java.util.Arrays.fill(in, NONE);
        in[3] = 7;
        r.tick(false, false, in, 40); // 16 signals, no signal as 0
        in[3] = 8;
        r.tick(false, false, in, 40);
        assertEquals(32, r.size());
        assertFalse(r.recording); // a third step would not fit in 40
        short[] tape = r.values();
        assertEquals(0, tape[0]);
        assertEquals(7, tape[3]);
        assertEquals(8, tape[19]);
        PunchCard.Player p = new PunchCard.Player();
        p.start(tape.length / 16, 1);
        assertEquals(7, p.output(tape, 16, 3));
        assertEquals(0, p.output(tape, 16, 4));
        p.tick(false, false, false, 1, 2);
        p.tick(false, false, false, 1, 2);
        assertEquals(8, p.output(tape, 16, 3));
    }

    /** The reader's loop as its block entity runs it: pins read and the step taken on even ticks, shown on odd ones. */
    private static int[] play(short[] card, int period, long start, int ticks) {
        PunchCard.Player p = new PunchCard.Player();
        int[] shown = new int[ticks];
        int out = NONE, next = NONE;
        boolean pin = false;
        for (int t = 0; t < ticks; t++) {
            if (SignalClock.samples(t)) pin = t >= start && t < start + 2;
            p.tick(pin, false, false, period, card.length);
            if (SignalClock.samples(t)) next = p.output(card, 1, 0);
            else out = next;
            shown[t] = out;
        }
        return shown;
    }

    @Test
    void aClockedReaderShowsEveryStepForItsWholePeriod() {
        short[] card = {5, 6, 7};
        for (int period = 1; period <= 3; period++) {
            int[] shown = play(card, period, 10, 60);
            for (int t = 0; t < shown.length; t++) {
                int step = t < 11 ? -1 : (t - 11) / (2 * period);
                assertEquals(step < 0 || step >= card.length ? NONE : card[step], shown[t], "period " + period + " tick " + t);
            }
        }
    }

    @Test
    void aWriterCopiesAReader() {
        short[] card = {5, 6, 7, 8};
        int[] shown = play(card, 1, 10, 40);
        PunchCard.Recorder r = new PunchCard.Recorder();
        for (int t = 0; t < shown.length; t++) {
            if (!SignalClock.samples(t)) continue; // the writer's tick
            if (t == 12) r.start();
            if (shown[t] == NONE) r.pause();
            r.tick(false, false, new int[] {shown[t]}, 100);
        }
        assertArrayEquals(card, r.values());
    }
}
