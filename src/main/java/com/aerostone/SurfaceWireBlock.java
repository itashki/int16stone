package com.aerostone;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A flat wire laid on any face of a block; it joins the surface wires of its colour on the same face, and connectors beside it. */
public class SurfaceWireBlock extends WirePipeBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    // indexed by Direction.get3DDataValue(): down, up, north, south, west, east
    private static final VoxelShape[] SHAPES = {
        Block.box(0, 14, 0, 16, 16, 16), Block.box(0, 0, 0, 16, 2, 16),
        Block.box(0, 0, 14, 16, 16, 16), Block.box(0, 0, 0, 16, 16, 2),
        Block.box(14, 0, 0, 16, 16, 16), Block.box(0, 0, 0, 2, 16, 16)};

    public SurfaceWireBlock(boolean multi, Properties properties) {
        super(multi, properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP));
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        return simpleCodec(p -> new SurfaceWireBlock(multi, p));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    @Override
    protected boolean joins(BlockState state, Direction d, BlockState neighbor) {
        Direction facing = state.getValue(FACING);
        return d.getAxis() != facing.getAxis() && super.joins(state, d, neighbor)
                && (!neighbor.is(this) || neighbor.getValue(FACING) == facing);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState state = defaultBlockState().setValue(FACING, ctx.getClickedFace());
        return state.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? withArms(state, ctx) : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos attached = pos.relative(facing.getOpposite());
        return level.getBlockState(attached).isFaceSturdy(level, attached, facing);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction d, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        return d == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)
                ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, d, neighbor, level, pos, neighborPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(FACING).get3DDataValue()];
    }
}
