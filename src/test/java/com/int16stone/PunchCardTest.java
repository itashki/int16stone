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
        assertEquals(NONE, p.output(card));
        p.tick(true, false, false, 1, card.length); // rising Start
        assertEquals(10, p.output(card));
        p.tick(true, false, false, 1, card.length); // period 1 = 2 game ticks
        assertEquals(20, p.output(card));
        p.tick(false, false, false, 1, card.length);
        assertEquals(20, p.output(card));
        p.tick(false, false, false, 1, card.length);
        assertEquals(30, p.output(card));
        p.tick(false, false, false, 1, card.length);
        p.tick(false, false, false, 1, card.length);
        assertEquals(PunchCard.Player.Mode.FINISHED, p.mode);
        assertEquals(NONE, p.output(card));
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
        assertEquals(1, p.output(card));
        assertTrue(p.paused(true));
        p.pause(); // from the GUI
        for (int i = 0; i < 10; i++) p.tick(false, false, false, 1, card.length);
        assertEquals(1, p.output(card));
        p.resume();
        p.tick(false, false, false, 1, card.length);
        p.tick(false, false, false, 1, card.length);
        assertEquals(2, p.output(card));
        p.tick(false, true, false, 1, card.length); // rising Stop
        assertEquals(PunchCard.Player.Mode.STOPPED, p.mode);
        assertEquals(NONE, p.output(card));
    }

    @Test
    void loopStartsOver() {
        short[] card = {7, 8};
        PunchCard.Player p = new PunchCard.Player();
        p.loop = true;
        p.start(card.length, 2); // 4 game ticks per signal
        for (int i = 0; i < 8; i++) p.tick(false, false, false, 2, card.length);
        assertEquals(PunchCard.Player.Mode.PLAYING, p.mode);
        assertEquals(7, p.output(card));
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
        for (int i = 0; i < 4; i++) r.tick(false, false, i == 0 ? NONE : i, 100);
        assertArrayEquals(new short[] {9, 0, 2}, r.values()); // no signal records 0
        r.tick(true, false, 5, 100); // rising Start clears
        assertArrayEquals(new short[] {5}, r.values());
        r.tick(true, true, 6, 100); // Pause pin holds
        r.tick(true, true, 6, 100);
        assertArrayEquals(new short[] {5}, r.values());
        r.pause();
        r.tick(false, false, 7, 100);
        assertArrayEquals(new short[] {5}, r.values());
    }

    @Test
    void writerStopsWhenFull() {
        PunchCard.Recorder r = new PunchCard.Recorder();
        r.start();
        for (int i = 0; i < 20; i++) r.tick(false, false, 1, 3);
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
}
