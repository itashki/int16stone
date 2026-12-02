package com.int16stone;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The state of one gate: its output, per-port channels (-1 = all; inputs then the output), its memory, the settings its
 * unwired inputs read (see {@link GateOp#defaults}), and one wire end per post: receivers on the inputs, a source on the output.
 * It reads its inputs and shows its output on {@link SignalClock}'s ticks, so a gate takes one redstone tick and a
 * change never calls into the next gate.
 */
public class SignalGateBlockEntity extends BlockEntity implements MenuProvider, PostHost {
    private static final int NONE = SignalNetwork.NONE;

    public final GateOp op;
    private final int[] channels, settings;
    private final GateOp.State st = new GateOp.State();
    private int output = NONE;
    private int high = 1; // a Bit Splitter's value for a set bit, applied with the output
    private final SignalClock.Latch latch = new SignalClock.Latch();

    private final List<WireEnd> ends;

    public SignalGateBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.SIGNAL_GATE_BE.get(), pos, state);
        op = ((SignalGateBlock) state.getBlock()).op;
        channels = new int[op.inputs() + 1];
        Arrays.fill(channels, -1);
        settings = op.defaults();
        ends = WireEnd.create(this, op.inputs() + 1);
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    @Override
    public boolean receiver(WireEnd end) {
        return end.port < op.inputs();
    }

    @Override
    public void sources(WireEnd end, int[] out) {
        if (end.port == op.inputs()) for (int k = 0; k < out.length; k++) out[k] = outputOn(k);
    }

    /** An input post read something new. The gate reads it on its next sample tick, never from inside the push. */
    @Override
    public void signalsChanged(WireEnd end, boolean notify) {
        setChanged();
    }

    @Override
    public void serverTick() {
        PostHost.super.serverTick();
        if (level == null || level.isClientSide) return;
        if (SignalClock.samples(level.getGameTime())) sample();
        else publish();
    }

    /** The signals on input {@code i}, freshly read without notifying, so an evaluation does not re-enter itself. */
    private int[] input(int i) {
        ends.get(i).refresh(false);
        return ends.get(i).signals();
    }

    /** Pushes what the output now carries through its network. */
    private void pushOutput() {
        WireEnd.propagate(level, ends.get(op.inputs()).node());
    }

    /** Menu data: the port channels, then the settings of the input ports (see {@link SignalGateMenu}). The server clamps what the menu sets. */
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            if (i < SignalGateMenu.PORTS) return i < channels.length ? channels[i] : -1;
            int port = i - SignalGateMenu.PORTS;
            return op.hasSetting(port) ? settings[port] : 0;
        }

        @Override
        public void set(int i, int v) {
            if (i < SignalGateMenu.PORTS) {
                if (i >= channels.length) return;
                channels[i] = Mth.clamp(v, -1, SignalNetwork.CHANNELS - 1);
            } else {
                int port = i - SignalGateMenu.PORTS;
                if (!op.hasSetting(port)) return;
                settings[port] = op.clampSetting(port, v);
            }
            sync();
            if (level == null || level.isClientSide) return;
            // a new output channel changes what the wires carry even when the value stays
            if (i == op.inputs()) pushOutput();
        }

        @Override
        public int getCount() {
            return SignalGateMenu.SLOTS;
        }
    };

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SignalGateMenu(id, data, ContainerLevelAccess.create(level, worldPosition), op);
    }

    public int output() {
        return output;
    }

    /** The channel post {@code port} is set to, -1 for all. */
    public int channel(int port) {
        return channels[port];
    }

    /**
     * What post {@code port} carries now: an input as the gate reads it, or the output. An input is searched afresh, so
     * a client gets it right too (it is never sent what an input post last read).
     */
    public int reading(int port) {
        return port == op.inputs() ? output : op.read(port, ends.get(port).networkSignals(), channels[port], settings);
    }

    /** The output as a source sees it: on its chosen channel, or on all of them; a Bit Splitter's bit {@code channel} on that channel. */
    public int outputOn(int channel) {
        int c = channels[op.inputs()];
        if (c >= 0 && c != channel) return NONE;
        return op.splits() ? GateOp.bit(output, channel, high) : output;
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** A sample tick: reads the inputs and works out the output, which the next tick's {@link #publish} shows. */
    private void sample() {
        int[] in = new int[op.inputs()];
        for (int i = 0; i < in.length; i++) in[i] = op.read(i, input(i), channels[i], settings); // without a signal, its GUI value
        if (op.explodes(in)) { // a real zero signal only; NONE reads as 0 but is safe
            level.removeBlock(worldPosition, false);
            level.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 2f, Level.ExplosionInteraction.BLOCK);
            return;
        }
        int q = st.q;
        boolean prev = st.prev;
        int rev = st.rev;
        long now = level.getGameTime();
        int out = op.eval(in, st, now, Int16stoneConfig.OVERFLOW.get());
        if (q != st.q || prev != st.prev || rev != st.rev) setChanged();
        latch.sample(out, op.splits() ? in[1] : high);
    }

    /** A publish tick: shows what the last sample worked out, and tells the output's network when it is new. */
    private void publish() {
        if (!latch.take() || latch.value() == output && latch.high() == high) return;
        output = latch.value();
        high = latch.high();
        sync();
        pushOutput();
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
        tag.remove("line_t"); // a delay's history is the server's business
        tag.remove("line_v");
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("output", output);
        if (op.splits()) tag.putInt("high", high);
        tag.putIntArray("channels", channels);
        tag.putInt("q", st.q);
        tag.putBoolean("prev", st.prev);
        tag.putIntArray("settings", settings);
        if (op == GateOp.DELAY) {
            tag.putLongArray("line_t", st.lineTimes());
            tag.putIntArray("line_v", st.lineValues());
        }
        WireEnd.saveAll(ends, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // NBT can come from an old world or /data, so keep it in range.
        int o = tag.getInt("output");
        output = !tag.contains("output") || o == NONE ? NONE : Mth.clamp(o, SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
        // A gate saved before it got more inputs (timer, random) has fewer ports: its last one is still the output.
        high = tag.contains("high") ? Mth.clamp(tag.getInt("high"), SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL) : 1;
        int[] c = tag.getIntArray("channels");
        for (int i = 0; i < channels.length; i++) {
            int old = saved(i, c.length);
            channels[i] = old < 0 ? -1 : Mth.clamp(c[old], -1, SignalNetwork.CHANNELS - 1);
        }
        int q = tag.getInt("q");
        st.q = !tag.contains("q") || q == NONE ? NONE : Mth.clamp(q, SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
        st.prev = tag.getBoolean("prev");
        if (tag.contains("line_t")) st.setLine(tag.getLongArray("line_t"), tag.getIntArray("line_v")); // absent from a client update
        int[] set = tag.getIntArray("settings");
        String[] legacy = op == GateOp.TIMER ? new String[] {"length", "period", "strength"} : op == GateOp.RANDOM ? new String[] {"lo", "hi"} : new String[0];
        int[] def = op.defaults();
        for (int i = 0; i < settings.length; i++) {
            if (!op.hasSetting(i)) continue;
            settings[i] = i < set.length ? op.clampSetting(i, set[i])
                    : i < legacy.length && tag.contains(legacy[i]) ? op.clampSetting(i, tag.getInt(legacy[i])) : def[i];
        }
        ListTag ports = tag.getList("ports", Tag.TAG_COMPOUND);
        for (int i = 0; i < ends.size(); i++) {
            int old = saved(i, ports.size());
            ends.get(i).load(old < 0 ? new CompoundTag() : ports.getCompound(old));
        }
    }

    /** Where port {@code i} is in a saved list of {@code count} ports (inputs, then the output), -1 for an input newer than the save. */
    private int saved(int i, int count) {
        return i == op.inputs() ? count - 1 : i < count - 1 ? i : -1;
    }
}
