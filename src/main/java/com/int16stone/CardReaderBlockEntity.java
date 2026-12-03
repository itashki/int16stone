package com.int16stone;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Punch Card Reader: plays its card's signals in order on its output post, one step per period: a Punch Card's
 * signal on every channel, a Punch Tape's 16 signals one per channel. Posts: Start, Stop,
 * Pause, Period (redstone ticks per signal; without a signal, the GUI's period), then the output. See {@link PunchCard.Player}.
 */
public class CardReaderBlockEntity extends CardDeviceBlockEntity {
    public static final int START = 0, STOP = 1, PAUSE = 2, PERIOD = 3, OUT = 4;
    private static final String[] PORTS = {"start", "stop", "pause", "period", "out"};

    private final PunchCard.Player player = new PunchCard.Player();
    private short[] values = new short[0];
    private int period = 1; // the GUI's, in redstone ticks
    private int width = PunchCard.CARD;
    private final int[] output = filled(); // per channel: a card's signal on all of them, a tape's on each
    private final int[] next = filled(); // the step as of the last sample tick, which the publish tick shows

    private static int[] filled() {
        int[] a = new int[SignalNetwork.CHANNELS];
        Arrays.fill(a, SignalNetwork.NONE);
        return a;
    }
    private boolean pausePin, startPin, stopPin, fresh = true; // fresh: a pin already high when the reader loads is no edge
    private int periodNow = 1; // the period as last read

    public CardReaderBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.CARD_READER_BE.get(), pos, state, PORTS.length);
    }

    @Override
    public boolean receiver(WireEnd end) {
        return end.port != OUT;
    }

    @Override
    public void sources(WireEnd end, int[] out) {
        if (end.port == OUT) System.arraycopy(output, 0, out, 0, out.length);
    }

    @Override
    public String portKey(int port) {
        return "gui.int16stone.card.port." + PORTS[port];
    }

    @Override
    public int reading(int port) {
        return port == OUT ? SignalNetwork.max(output) : super.reading(port);
    }

    /** Automation takes the card once it has played through (never while looping), or at once if it has no steps to play. */
    @Override
    protected boolean released() {
        return player.mode == PunchCard.Player.Mode.FINISHED || steps() == 0;
    }

    /** Redstone ticks per signal: the Period pin's signal, else the GUI's. */
    private int period() {
        int p = pin(PERIOD);
        return p == SignalNetwork.NONE ? period : Mth.clamp(p, 1, PunchCard.MAX_PERIOD);
    }

    @Override
    protected void cardChanged() {
        values = PunchCardItem.signals(card).values();
        width = width();
        player.stop();
    }

    @Override
    public void serverTick() {
        super.serverTick();
        // the pins are read and the output changes on SignalClock's ticks, so playback does not depend on what ticks first
        if (SignalClock.samples(level.getGameTime()) || fresh) {
            pausePin = PunchCard.high(pin(PAUSE));
            startPin = PunchCard.high(pin(START));
            stopPin = PunchCard.high(pin(STOP));
            periodNow = period();
        }
        if (fresh) player.seePins(startPin, stopPin);
        fresh = false;
        if (player.tick(startPin, stopPin, pausePin, periodNow, steps())) setChanged();
        // the step is taken on the sample tick and shown on the next: shown straight away, a step that ends on a
        // publish tick would be skipped
        if (SignalClock.samples(level.getGameTime())) capture();
        else emit();
    }

    private int steps() {
        return values.length / width;
    }

    private void capture() {
        for (int k = 0; k < next.length; k++) next[k] = player.output(values, width, k);
    }

    /** Puts the captured step on the output post when it changed. */
    private void emit() {
        if (Arrays.equals(next, output) || level == null) return;
        System.arraycopy(next, 0, output, 0, next.length);
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS); // the portable reader shows it
        WireEnd.propagate(level, ends.get(OUT).node());
    }

    @Override
    protected void writeClient(CompoundTag tag) {
        tag.putIntArray("output", output);
    }

    @Override
    protected void readClient(CompoundTag tag) {
        readOutput(tag.getIntArray("output"));
    }

    private void readOutput(int[] saved) {
        for (int k = 0; k < output.length; k++)
            output[k] = k >= saved.length || saved[k] == SignalNetwork.NONE ? SignalNetwork.NONE
                    : Mth.clamp(saved[k], SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
    }

    @Override
    protected void button(int id) {
        switch (id) {
            case CardDeviceMenu.START -> player.start(steps(), period());
            case CardDeviceMenu.STOP -> player.stop();
            case CardDeviceMenu.PAUSE -> player.pause();
            case CardDeviceMenu.RESUME -> player.resume();
            case CardDeviceMenu.LOOP_BUTTON -> player.loop = !player.loop;
            default -> period = Mth.clamp(id - CardDeviceMenu.PERIOD_BASE, 1, PunchCard.MAX_PERIOD);
        }
        setChanged();
        capture(); // a player's click is outside the block entity ticks, so it shows at once
        emit();
    }

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            return switch (i) {
                case CardDeviceMenu.STATUS -> switch (player.mode) {
                    case STOPPED -> CardDeviceMenu.IDLE;
                    case FINISHED -> CardDeviceMenu.DONE;
                    case PLAYING -> player.paused(pausePin) ? CardDeviceMenu.HELD : CardDeviceMenu.RUNNING;
                };
                case CardDeviceMenu.PERIOD -> period;
                case CardDeviceMenu.LOOP -> player.loop ? 1 : 0;
                case CardDeviceMenu.POS, CardDeviceMenu.POS + 1 -> CardDeviceMenu.half(player.pos, i - CardDeviceMenu.POS);
                case CardDeviceMenu.SIZE, CardDeviceMenu.SIZE + 1 -> CardDeviceMenu.half(steps(), i - CardDeviceMenu.SIZE);
                default -> CardDeviceMenu.half(Int16stoneConfig.maxCardSteps() / width, i - CardDeviceMenu.MAX);
            };
        }

        @Override
        public void set(int i, int v) {
        }

        @Override
        public int getCount() {
            return CardDeviceMenu.COUNT;
        }
    };

    @Override
    protected ContainerData data() {
        return data;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag s = new CompoundTag();
        s.putInt("mode", player.mode.ordinal());
        s.putBoolean("held", player.held);
        s.putBoolean("loop", player.loop);
        s.putInt("pos", player.pos);
        s.putInt("wait", player.wait);
        s.putInt("period", period);
        s.putIntArray("output", output);
        tag.put("state", s);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        CompoundTag s = tag.getCompound("state");
        PunchCard.Player.Mode[] modes = PunchCard.Player.Mode.values();
        player.mode = modes[Mth.clamp(s.getInt("mode"), 0, modes.length - 1)];
        player.held = s.getBoolean("held");
        player.loop = s.getBoolean("loop");
        player.pos = Mth.clamp(s.getInt("pos"), 0, Math.max(0, steps() - 1));
        player.wait = s.getInt("wait");
        period = s.contains("period") ? Mth.clamp(s.getInt("period"), 1, PunchCard.MAX_PERIOD) : 1;
        readOutput(s.getIntArray("output"));
    }
}
