package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A plate with posts. Its block entity is a {@link PostHost}; by default a plain {@link PostBlockEntity},
 * which asks this block what its posts do.
 */
public abstract class PostBlock extends PlateBlock implements EntityBlock {
    protected PostBlock(Properties properties, PostSpot... spots) {
        super(properties, spots);
    }

    /** Whether the post reads its network. Asked by {@link PostBlockEntity}. */
    protected boolean receiver(int port) {
        return false;
    }

    /** Writes what the post emits per channel into {@code out}, which arrives all NONE. Asked by {@link PostBlockEntity}. */
    protected void sources(BlockState state, int port, int[] out) {
    }

    /** Whether clients need what a receiver post reads (the Reader draws it); otherwise a change is only saved, not sent. */
    protected boolean showsSignals() {
        return false;
    }

    /** A receiver post read something new. Called by {@link PostBlockEntity} on the server. */
    protected void signalsChanged(BlockState state, Level level, BlockPos pos, WireEnd end) {
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PostBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (l, p, s, be) -> {
            if (be instanceof PostHost host) host.serverTick();
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        // !moved: a mod moving this block, e.g. Sable assembling a sub-level, carries the block entity and its wires along
        if (!level.isClientSide && !moved && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof WireEnd.Host host) {
            for (WireEnd e : host.ends()) e.cutWires();
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
