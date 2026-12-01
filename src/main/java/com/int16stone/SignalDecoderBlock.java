package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** The Signal Decoder: turns the biggest signal its post reads into redstone power on every side, clamped to 0-15 (no signal gives 0). */
public class SignalDecoderBlock extends PostBlock {
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    public SignalDecoderBlock(Properties properties) {
        super(properties, PostSpot.CENTRE);
        registerDefaultState(stateDefinition.any().setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWER);
    }

    @Override
    protected boolean receiver(int port) {
        return true;
    }

    @Override
    protected void signalsChanged(BlockState state, Level level, BlockPos pos, WireEnd end) {
        int power = Mth.clamp(SignalNetwork.max(end.signals()), 0, 15);
        if (power != state.getValue(POWER)) level.setBlock(pos, state.setValue(POWER, power), Block.UPDATE_ALL);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWER);
    }
}
