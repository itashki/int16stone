package com.aerostone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The cut sides of a block wire cell: bit {@code Direction.get3DDataValue()} of {@code cut} stops the wire there (nbt int {@code cut}). */
public class WireBlockEntity extends BlockEntity {
    private int cut;

    public WireBlockEntity(BlockPos pos, BlockState state) {
        super(Aerostone.WIRE_BE.get(), pos, state);
    }

    /** False where there is no entity, as in old saves and while a chunk is still loading. */
    public static boolean isCut(BlockGetter level, BlockPos pos, Direction side) {
        return level.getBlockEntity(pos) instanceof WireBlockEntity w && (w.cut >> side.get3DDataValue() & 1) != 0;
    }

    public void cutSide(Direction side, boolean on) {
        int bit = 1 << side.get3DDataValue();
        setCut(on ? cut | bit : cut & ~bit);
    }

    public void setCut(int mask) {
        mask &= 63;
        if (mask == cut) return;
        cut = mask;
        setChanged();
        if (level == null) return;
        BlockState state = getBlockState();
        if (level.isClientSide) {
            // the cell and its neighbours draw their arms from the cuts
            level.sendBlockUpdated(worldPosition, state, state, 0);
            for (Direction d : Direction.values()) {
                BlockPos n = worldPosition.relative(d);
                level.sendBlockUpdated(n, level.getBlockState(n), level.getBlockState(n), 0);
            }
            return;
        }
        BlockState arms = Block.updateFromNeighbourShapes(state, level, worldPosition);
        if (arms != state) level.setBlock(worldPosition, arms, Block.UPDATE_ALL);
        arms.updateNeighbourShapes(level, worldPosition, Block.UPDATE_ALL);
        level.sendBlockUpdated(worldPosition, arms, arms, Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("cut", cut);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // also the path of data merge, so a hand-edited mask updates the arms
        setCut(tag.getInt("cut"));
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
