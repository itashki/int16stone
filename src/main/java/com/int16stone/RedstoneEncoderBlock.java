package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Turns the redstone power it receives (0-15) into an int16stone signal on all 16 channels, read by connectors on it. */
public class RedstoneEncoderBlock extends Block {
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    public RedstoneEncoderBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWER);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        refresh(level, pos, state);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean moving) {
        refresh(level, pos, state);
    }

    /** Keeps the stored power equal to the redstone around the block; connectors read it from the state. */
    private static void refresh(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) return;
        int power = Mth.clamp(level.getBestNeighborSignal(pos), 0, 15);
        if (power != state.getValue(POWER)) level.setBlock(pos, state.setValue(POWER, power), Block.UPDATE_CLIENTS);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return false;
    }
}
