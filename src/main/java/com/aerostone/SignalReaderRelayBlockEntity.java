package com.aerostone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds nothing; a block entity renderer needs a block entity to draw for. */
public class SignalReaderRelayBlockEntity extends BlockEntity {
    public SignalReaderRelayBlockEntity(BlockPos pos, BlockState state) {
        super(Aerostone.SIGNAL_READER_RELAY_BE.get(), pos, state);
    }
}
