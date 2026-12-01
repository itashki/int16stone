package com.int16stone;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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

/** The state of one gate: its output, per-port channels (-1 = all; inputs then the output), flip-flop memory and timer settings. */
public class SignalGateBlockEntity extends BlockEntity implements MenuProvider {
    private static final int NONE = SignalNetwork.NONE;
    private static final int MAX_TIMER = Short.MAX_VALUE;

    public final GateOp op;
    private final int[] channels;
    private final GateOp.State st = new GateOp.State();
    private int output = NONE;
    private int length = 10, period = 20, strength = 1;
    private long lastChange = Long.MIN_VALUE / 2;

    public SignalGateBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.SIGNAL_GATE_BE.get(), pos, state);
        op = ((SignalGateBlock) state.getBlock()).op;
        channels = new int[op.inputs() + 1];
        Arrays.fill(channels, -1);
    }

    /** Menu data: 0..2 port channels, 3 length, 4 period, 5 strength. The server clamps what the menu sets. */
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            return i < 3 ? (i < channels.length ? channels[i] : -1) : i == 3 ? length : i == 4 ? period : strength;
        }

        @Override
        public void set(int i, int v) {
            if (i < 3) {
                if (i >= channels.length) return;
                channels[i] = Mth.clamp(v, -1, SignalNetwork.CHANNELS - 1);
            } else if (i == 3) length = Mth.clamp(v, 0, MAX_TIMER);
            else if (i == 4) period = Mth.clamp(v, 0, MAX_TIMER);
            else strength = Mth.clamp(v, SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
            sync();
            if (level == null || level.isClientSide) return;
            evaluate();
            // a new output channel changes what the wires carry even when the value stays
            if (i == op.inputs()) ConnectorBlockEntity.propagate(level, worldPosition.relative(getBlockState().getValue(SignalGateBlock.FACING)));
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

    /** The output as a source sees it: on its chosen channel, or on all of them. */
    public int outputOn(int channel) {
        int c = channels[op.inputs()];
        return c < 0 || c == channel ? output : NONE;
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Reads the inputs, evaluates, and applies a new output at most once per 2 game ticks (a held change is applied by a later tick). */
    public void evaluate() {
        if (level == null || level.isClientSide) return;
        BlockState state = getBlockState();
        int[] in = new int[op.inputs()];
        // shortcut: each evaluation searches every input network, every tick; share searches per network if gates lag
        for (int i = 0; i < in.length; i++) {
            int[] s = ConnectorBlockEntity.refreshFace(level, worldPosition, SignalGateBlock.face(state, i));
            in[i] = s == null ? NONE : channels[i] < 0 ? SignalNetwork.max(s) : s[channels[i]];
        }
        if (op == GateOp.TIMER) { // its inputs only override the GUI values
            if (in[0] == NONE) in[0] = length;
            if (in[1] == NONE) in[1] = period;
        }
        if (op.explodes(in)) { // a real zero signal only; NONE reads as 0 but is safe
            level.removeBlock(worldPosition, false);
            level.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 2f, Level.ExplosionInteraction.BLOCK);
            return;
        }
        int q = st.q;
        boolean prev = st.prev;
        long now = level.getGameTime();
        int out = op.eval(in, st, now, Int16stoneConfig.OVERFLOW.get());
        if (op == GateOp.TIMER && out == 1) out = strength; // the timer's on value
        if (q != st.q || prev != st.prev) setChanged();
        if (out == output || now - lastChange < 2) return;
        output = out;
        lastChange = now;
        sync();
        ConnectorBlockEntity.propagate(level, worldPosition.relative(state.getValue(SignalGateBlock.FACING)));
    }

    /** The gate was turned: its output face moved, so both the old and the new output network resettle. */
    public void rotated(Direction old) {
        ConnectorBlockEntity.invalidate(level);
        ConnectorBlockEntity.propagate(level, worldPosition.relative(old));
        evaluate();
        ConnectorBlockEntity.propagate(level, worldPosition.relative(getBlockState().getValue(SignalGateBlock.FACING)));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("output", output);
        tag.putIntArray("channels", channels);
        tag.putInt("q", st.q);
        tag.putBoolean("prev", st.prev);
        tag.putInt("length", length);
        tag.putInt("period", period);
        tag.putInt("strength", strength);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // NBT can come from an old world or /data, so keep it in range.
        int o = tag.getInt("output");
        output = !tag.contains("output") || o == NONE ? NONE : Mth.clamp(o, SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
        int[] c = tag.getIntArray("channels");
        for (int i = 0; i < channels.length; i++) channels[i] = i < c.length ? Mth.clamp(c[i], -1, SignalNetwork.CHANNELS - 1) : -1;
        st.q = Mth.clamp(tag.getInt("q"), SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
        st.prev = tag.getBoolean("prev");
        length = tag.contains("length") ? Mth.clamp(tag.getInt("length"), 0, MAX_TIMER) : 10;
        period = tag.contains("period") ? Mth.clamp(tag.getInt("period"), 0, MAX_TIMER) : 20;
        strength = tag.contains("strength") ? Mth.clamp(tag.getInt("strength"), SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL) : 1;
    }
}
