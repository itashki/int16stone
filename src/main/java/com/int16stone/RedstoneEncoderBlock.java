package com.int16stone;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** The Redstone Encoder: its post emits the redstone power around the plate (0-15) on all 16 channels. */
public class RedstoneEncoderBlock extends PostBlock {
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    public RedstoneEncoderBlock(Properties properties) {
        super(properties, PostSpot.CENTRE);
        registerDefaultState(stateDefinition.any().setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWER);
    }

    @Override
    protected void sources(BlockState state, int port, int[] out) {
        Arrays.fill(out, state.getValue(POWER));
    }

    // Not at once: a state set from inside onPlace is overwritten in the new block entity by the state being placed,
    // which would leave the entity believing the power is still 0.
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (!oldState.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        refresh(level, pos, state);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean moving) {
        refresh(level, pos, state);
    }

    /** Keeps the stored power equal to the redstone around the plate; the post reads it from the state. */
    private static void refresh(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) return;
        int power = Mth.clamp(level.getBestNeighborSignal(pos), 0, 15);
        if (power == state.getValue(POWER)) return;
        level.setBlock(pos, state.setValue(POWER, power), Block.UPDATE_CLIENTS);
        WireEnd.forget(level, new WireEnd.Node(pos, 0));
    }

    // dust should run up to the plate, as it does to a lamp
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return true;
    }
}
