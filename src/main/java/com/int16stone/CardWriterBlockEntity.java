package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Punch Card Writer: records its input onto its card once per redstone tick (on the game ticks {@link SignalClock}
 * reads on, as it reads its pins): on a Punch Card the most over the
 * channels, on a Punch Tape every channel (no signal as 0). Posts: the input, Start, Pause. See
 * {@link PunchCard.Recorder}. It records into a buffer and puts it on the card when recording stops, the world saves or
 * the card comes out, so the card (up to the size limit) is not copied every tick. A recording writer keeps its card.
 */
public class CardWriterBlockEntity extends CardDeviceBlockEntity {
    public static final int IN = 0, START = 1, PAUSE = 2;
    private static final String[] PORTS = {"in", "start", "pause"};

    private final PunchCard.Recorder rec = new PunchCard.Recorder();
    private boolean dirty, pausePin, fresh = true; // dirty: the buffer has signals the card lacks
    private boolean wrote; // recorded onto this card since it went in

    public CardWriterBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.CARD_WRITER_BE.get(), pos, state, PORTS.length);
    }

    @Override
    public boolean receiver(WireEnd end) {
        return true;
    }

    @Override
    public void sources(WireEnd end, int[] out) {
    }

    @Override
    public String portKey(int port) {
        return "gui.int16stone.card.port." + PORTS[port];
    }

    @Override
    protected void cardChanged() {
        short[] v = PunchCardItem.signals(card).values();
        rec.load(v.length % width() == 0 ? v : java.util.Arrays.copyOf(v, v.length - v.length % width())); // whole steps only
        dirty = false;
        wrote = false;
    }

    /**
     * Automation takes the card once something was recorded onto it and the recording is paused (from the GUI, by the
     * Pause pin, or because the card is full). Unlike a player, it may take a card its Pause pin holds, so a writer run
     * only by its pins can hand its card on.
     */
    @Override
    protected boolean released() {
        return wrote && (!rec.recording || pausePin);
    }

    @Override
    protected void bake() {
        if (!dirty || card.isEmpty()) return;
        PunchCardItem.set(card, CardSignals.of(rec.values()));
        dirty = false;
    }

    @Override
    protected ItemStack baked() {
        ItemStack out = card.copy();
        if (dirty && !out.isEmpty()) PunchCardItem.set(out, CardSignals.of(rec.values()));
        return out;
    }

    /** Whether another step no longer fits. */
    private boolean full() {
        return rec.size() + width() > Int16stoneConfig.maxCardSteps();
    }

    @Override
    public boolean cardLocked() {
        return rec.recording;
    }

    @Override
    public void serverTick() {
        super.serverTick();
        if (card.isEmpty() || !SignalClock.samples(level.getGameTime())) return;
        boolean start = PunchCard.high(pin(START));
        pausePin = PunchCard.high(pin(PAUSE));
        if (fresh) rec.seePin(start);
        fresh = false;
        boolean was = rec.recording;
        // a card records the most over the channels; a tape every channel, no signal as 0
        int[] in = width() == 1 ? new int[] {pin(IN)} : pins(IN).clone();
        if (rec.tick(start, pausePin, in, Int16stoneConfig.maxCardSteps())) {
            dirty = true;
            setChanged();
        }
        if (rec.recording && !wrote) {
            wrote = true;
            setChanged();
        }
        if (was && !rec.recording) bake(); // the card filled up
    }

    @Override
    protected void button(int id) {
        if (card.isEmpty()) return;
        switch (id) {
            case CardDeviceMenu.START -> {
                rec.start();
                dirty = wrote = true;
            }
            case CardDeviceMenu.RESUME -> {
                if (!full()) {
                    rec.resume();
                    wrote = true;
                }
            }
            case CardDeviceMenu.PAUSE, CardDeviceMenu.STOP -> {
                rec.pause();
                bake();
            }
            default -> {
                return;
            }
        }
        setChanged();
    }

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            return switch (i) {
                case CardDeviceMenu.STATUS -> rec.recording ? pausePin ? CardDeviceMenu.HELD : CardDeviceMenu.RUNNING
                        : !card.isEmpty() && full() ? CardDeviceMenu.DONE : CardDeviceMenu.IDLE;
                case CardDeviceMenu.POS, CardDeviceMenu.POS + 1, CardDeviceMenu.SIZE, CardDeviceMenu.SIZE + 1 ->
                        CardDeviceMenu.half(rec.size() / width(), (i - CardDeviceMenu.POS) % 2);
                case CardDeviceMenu.MAX, CardDeviceMenu.MAX + 1 -> CardDeviceMenu.half(Int16stoneConfig.maxCardSteps() / width(), i - CardDeviceMenu.MAX);
                default -> 0;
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
        super.saveAdditional(tag, registries); // bakes the buffer onto the card
        CompoundTag s = new CompoundTag();
        s.putBoolean("recording", rec.recording);
        s.putBoolean("wrote", wrote);
        tag.put("state", s);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!card.isEmpty() && tag.getCompound("state").getBoolean("recording")) rec.resume();
        wrote = !card.isEmpty() && tag.getCompound("state").getBoolean("wrote");
    }
}
