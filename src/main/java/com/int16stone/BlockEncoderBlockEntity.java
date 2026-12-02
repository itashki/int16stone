package com.int16stone;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.util.Mth;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Holds the signal of the block it reads: the item units of its inventory when it holds items (chests, hoppers,
 * barrels, furnaces), otherwise its comparator output (0-15, e.g. a composter), otherwise 0. Solid blocks are not looked through.
 */
public class BlockEncoderBlockEntity extends BlockEntity implements PostHost {
    private int signal;
    private final List<WireEnd> ends = WireEnd.create(this, 1);

    public BlockEncoderBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.BLOCK_ENCODER_BE.get(), pos, state);
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    @Override
    public boolean receiver(WireEnd end) {
        return false;
    }

    @Override
    public void sources(WireEnd end, int[] out) {
        Arrays.fill(out, signal);
    }

    @Override
    public void signalsChanged(WireEnd end, boolean notify) {
    }

    @Override
    public void serverTick() {
        PostHost.super.serverTick();
        evaluate();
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

    public int signal() {
        return signal;
    }

    /** Server tick: recompute from the block read now, sync to clients only on a change. The post changes on {@link SignalClock}'s publish ticks. */
    void evaluate() {
        if (level == null || level.isClientSide || !SignalClock.publishes(level.getGameTime())) return;
        int value = read(level, worldPosition, getBlockState().getValue(BlockEncoderBlock.FACING));
        if (value == signal) return;
        signal = value;
        WireEnd.forget(level, ends.get(0).node());
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    static int read(Level level, BlockPos pos, Direction facing) {
        BlockPos target = pos.relative(facing);
        if (!level.isLoaded(target)) return 0;
        Direction side = facing.getOpposite();
        // inventory first: all slots, or the side's slots when the block offers no all-slot handler
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, target, null);
        if (items == null) items = level.getCapability(Capabilities.ItemHandler.BLOCK, target, side);
        if (items != null) {
            int total = 0;
            for (int slot = 0; slot < items.getSlots(); slot++) {
                ItemStack stack = items.getStackInSlot(slot);
                if (!stack.isEmpty()) total = EncoderUnits.add(total, stack.getCount(), stack.getMaxStackSize());
            }
            if (total > 0) return total;
        }
        // no items (or no inventory): the comparator output, e.g. a composter's fill level
        BlockState state = level.getBlockState(target);
        if (state.hasAnalogOutputSignal()) return state.getAnalogOutputSignal(level, target);
        return 0;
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
        tag.putInt("signal", signal);
        WireEnd.saveAll(ends, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        signal = Mth.clamp(tag.getInt("signal"), SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
        WireEnd.loadAll(ends, tag);
    }
}
