package com.int16stone;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * An instrument block's pin: it reads one channel (or the biggest, -1) and sends every change of the note signal to
 * the clients that have the block loaded ({@link InstrumentNotePayload}), which play it. It reads on
 * {@link SignalClock}'s sample ticks; a note with the late bit goes out one game tick later. The server plays nothing for
 * the value the pin has when the block loads; instead a client that loads the block starts the note held there (from
 * the update tag), so a held note sounds again after a reload or when a player comes near.
 */
public class InstrumentBlockEntity extends BlockEntity implements PostHost {
    /** The pin tip on a block facing north, in pixels: the middle of the back socket, 1 px in from the back face. */
    public static final double TIP_X = 8, TIP_Y = 8, TIP_Z = 15;

    private final List<WireEnd> ends;
    private int channel = -1;
    private boolean primed; // false until the first read after loading, which only remembers the value
    private int last = SignalNetwork.NONE;
    private int pending = SignalNetwork.NONE; // a late note to send on the next tick
    private boolean hasPending;
    /** Client only, for the renderer: how far the mouth is open (0-1) and when that was last worked out (System.nanoTime). */
    public float mouth;
    public long mouthTime;
    private boolean heard; // client only: the held note from the first update tag has been started

    public InstrumentBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.INSTRUMENT_BE.get(), pos, state);
        ends = WireEnd.create(this, 1);
    }

    private Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(InstrumentBlock.FACING) ? state.getValue(InstrumentBlock.FACING) : Direction.NORTH;
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    @Override
    public Vec3 anchor(WireEnd end) {
        double[] p = SignalLamp.turn(facing().get3DDataValue(), TIP_X, TIP_Y, TIP_Z);
        return new Vec3(p[0] / 16, p[1] / 16, p[2] / 16);
    }

    @Override
    public WireEnd endAt(Vec3 local) {
        return ends.get(0);
    }

    @Override
    public boolean receiver(WireEnd end) {
        return true;
    }

    @Override
    public void sources(WireEnd end, int[] out) {
    }

    @Override
    public void signalsChanged(WireEnd end, boolean notify) {
        setChanged();
    }

    /** The channel the pin reads, -1 for the biggest. */
    public int channel() {
        return channel;
    }

    public void setChannel(int c) {
        channel = Mth.clamp(c, -1, SignalNetwork.CHANNELS - 1);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** The signal the pin reads now, searched afresh so a client gets it right too. */
    public int reading() {
        return read(ends.get(0).networkSignals());
    }

    private int read(int[] signals) {
        if (signals == null) return SignalNetwork.NONE;
        return channel < 0 ? SignalNetwork.max(signals) : signals[channel];
    }

    @Override
    public void serverTick() {
        PostHost.super.serverTick();
        if (hasPending) {
            hasPending = false;
            send(pending);
        }
        // read on the clock's sample ticks only: the Reader changes its output on the others, so every instrument sees
        // a step at the same tick whatever order the block entities tick in, and a late note goes out exactly one tick on
        if (level == null || !SignalClock.samples(level.getGameTime())) return;
        int now = read(ends.get(0).signals());
        if (!primed) {
            primed = true;
            last = now;
            return;
        }
        if (now == last) return;
        last = now;
        Instrument.Note note = Instrument.decode(now);
        if (!note.silent() && note.late()) {
            pending = now;
            hasPending = true;
        } else {
            hasPending = false; // a note off (or an on-time note) in the step after a late one replaces it
            send(now);
        }
    }

    private void send(int signal) {
        // the casing has a pin but plays nothing
        if (!(level instanceof ServerLevel server) || !(getBlockState().getBlock() instanceof InstrumentBlock b) || b.instrument == null) return;
        // no signal goes out as 0, silence
        int v = signal == SignalNetwork.NONE ? 0 : signal & 0xffff;
        PacketDistributor.sendToPlayersTrackingChunk(server, new ChunkPos(worldPosition), new InstrumentNotePayload(worldPosition, v));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        ends.forEach(WireEnd::onLoad);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ends.forEach(WireEnd::onRemoved);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        tag.putInt("note", primed ? last : reading());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("channel", channel);
        WireEnd.saveAll(ends, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        channel = tag.contains("channel") ? Mth.clamp(tag.getInt("channel"), -1, SignalNetwork.CHANNELS - 1) : -1;
        WireEnd.loadAll(ends, tag);
        // a client that just loaded the block starts the note held on it (a drum hit is not held, so it stays quiet)
        if (level != null && level.isClientSide && !heard && tag.contains("note")) {
            heard = true;
            int signal = tag.getInt("note");
            if (getBlockState().getBlock() instanceof InstrumentBlock block && block.instrument != null && !block.instrument.drum && signal != SignalNetwork.NONE && !Instrument.decode(signal).silent()) {
                InstrumentBlock.sink.note(level, worldPosition, block.instrument, signal);
            }
        }
    }
}
