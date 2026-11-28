package com.aerostone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A post mounted on a block face; FACING is the direction it points away from that block. There is one block per ConnectorType, and its type decides which wires it takes. */
public class ConnectorBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** The block it is attached to is a wire pipe (not a surface wire); the pipe then joins it by its cell, not by an arm. */
    public static final BooleanProperty ON_PIPE = BooleanProperty.create("on_pipe");

    private static final VoxelShape UP = Block.box(6, 0, 6, 10, 8, 10);
    private static final VoxelShape DOWN = Block.box(6, 8, 6, 10, 16, 10);
    private static final VoxelShape NORTH = Block.box(6, 6, 8, 10, 10, 16);
    private static final VoxelShape SOUTH = Block.box(6, 6, 0, 10, 10, 8);
    private static final VoxelShape WEST = Block.box(8, 6, 6, 16, 10, 10);
    private static final VoxelShape EAST = Block.box(0, 6, 6, 8, 10, 10);

    private final ConnectorType type;

    public ConnectorBlock(ConnectorType type, Properties properties) {
        super(properties);
        this.type = type;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(ON_PIPE, false));
    }

    public ConnectorType type() {
        return type;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ON_PIPE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        BlockState state = defaultBlockState().setValue(FACING, face).setValue(ON_PIPE,
                isPipe(ctx.getLevel().getBlockState(ctx.getClickedPos().relative(face.getOpposite()))));
        return state.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos attached = pos.relative(facing.getOpposite());
        BlockState base = level.getBlockState(attached);
        return isPipe(base) || base.isFaceSturdy(level, attached, facing);
    }

    private static boolean isPipe(BlockState state) {
        return state.getBlock() instanceof WirePipeBlock && !(state.getBlock() instanceof SurfaceWireBlock);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction != state.getValue(FACING).getOpposite()) return state;
        return state.canSurvive(level, pos) ? state.setValue(ON_PIPE, isPipe(neighbor)) : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case UP -> UP;
            case DOWN -> DOWN;
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConnectorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (l, p, s, be) -> {
            if (be instanceof ConnectorBlockEntity c) c.serverTick();
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        // !moved: a mod moving this block, e.g. Sable assembling a sub-level, carries the block entity and its wires along
        if (!level.isClientSide && !moved && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof ConnectorBlockEntity be) {
            be.cutWires();
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
