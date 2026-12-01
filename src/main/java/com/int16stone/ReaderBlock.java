package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A receiver on all sides: the connectors mounted on it read their wires' signals, and it shows the
 * number on its four sides. It does not pass signals on.
 */
public class ReaderBlock extends Block implements EntityBlock {
    public ReaderBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReaderBlockEntity(pos, state);
    }
}
