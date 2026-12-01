package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds nothing; a block entity renderer needs a block entity to draw for. */
public class ReaderBlockEntity extends BlockEntity {
    public ReaderBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.READER_BE.get(), pos, state);
    }
}
