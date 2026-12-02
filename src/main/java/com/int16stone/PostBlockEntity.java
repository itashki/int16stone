package com.int16stone;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The posts of a plate that keeps no other state (reader, decoder, redstone encoder); the block says what they do. */
public class PostBlockEntity extends BlockEntity implements PostHost {
    private final List<WireEnd> ends;

    public PostBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.POST_BE.get(), pos, state);
        ends = WireEnd.create(this, ((PlateBlock) state.getBlock()).posts());
    }

    private PostBlock block() {
        return (PostBlock) getBlockState().getBlock();
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    @Override
    public boolean receiver(WireEnd end) {
        return block().receiver(end.port);
    }

    // The state comes from the level, not from this entity's copy: a block that changes its own state while it is being
    // placed leaves the copy one step behind.
    @Override
    public void sources(WireEnd end, int[] out) {
        BlockState state = level.getBlockState(worldPosition);
        if (state.getBlock() instanceof PostBlock block) block.sources(state, end.port, out);
    }

    @Override
    public void signalsChanged(WireEnd end, boolean notify) {
        setChanged();
        // only the Reader's table is drawn from these signals; a decoder clocked by a timer must not send a packet per change
        if (block().showsSignals()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        block().signalsChanged(getBlockState(), level, worldPosition, end);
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
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        WireEnd.saveAll(ends, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        WireEnd.loadAll(ends, tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
