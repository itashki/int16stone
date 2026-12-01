package com.int16stone;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * The Reader: one receiver post at the far edge; the 16 channels it reads are drawn on the plate, upright for whoever
 * placed it (client/PlateRenderer). It does not pass signals on.
 */
public class ReaderBlock extends PostBlock {
    public ReaderBlock(Properties properties) {
        super(properties, PostSpot.FRONT);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
    }

    @Override
    protected boolean receiver(int port) {
        return true;
    }

    @Override
    protected boolean showsSignals() {
        return true;
    }
}
