package com.int16stone;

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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A post mounted on a block face; FACING is the direction it points away from that block. Its role comes from the block it is mounted on, see ConnectorBlockEntity. */
public class ConnectorBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    // as wide as the post's 6 px foot
    private static final VoxelShape UP = Block.box(5, 0, 5, 11, 8, 11);
    private static final VoxelShape DOWN = Block.box(5, 8, 5, 11, 16, 11);
    private static final VoxelShape NORTH = Block.box(5, 5, 8, 11, 11, 16);
    private static final VoxelShape SOUTH = Block.box(5, 5, 0, 11, 11, 8);
    private static final VoxelShape WEST = Block.box(8, 5, 5, 16, 11, 11);
    private static final VoxelShape EAST = Block.box(0, 5, 5, 8, 11, 11);

    // the reel stand of a big connector, rotated like blockstates/big_wire_connector.json
    private static final VoxelShape BIG_UP = Block.box(2, 0, 5, 14, 11, 11);
    private static final VoxelShape BIG_DOWN = Block.box(2, 5, 5, 14, 16, 11);
    private static final VoxelShape BIG_NORTH = Block.box(2, 5, 5, 14, 11, 16);
    private static final VoxelShape BIG_SOUTH = Block.box(2, 5, 0, 14, 11, 11);
    private static final VoxelShape BIG_WEST = Block.box(5, 5, 2, 16, 11, 14);
    private static final VoxelShape BIG_EAST = Block.box(0, 5, 2, 11, 11, 14);

    /** A big connector joins only big wires (and plain ones); it never reads or emits a signal, it just relays. */
    public final boolean big;

    public ConnectorBlock(boolean big, Properties properties) {
        super(properties);
        this.big = big;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        BlockState state = defaultBlockState().setValue(FACING, face);
        return state.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos attached = pos.relative(facing.getOpposite());
        BlockState base = level.getBlockState(attached);
        return base.isFaceSturdy(level, attached, facing);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction != state.getValue(FACING).getOpposite()) return state;
        return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case UP -> big ? BIG_UP : UP;
            case DOWN -> big ? BIG_DOWN : DOWN;
            case NORTH -> big ? BIG_NORTH : NORTH;
            case SOUTH -> big ? BIG_SOUTH : SOUTH;
            case WEST -> big ? BIG_WEST : WEST;
            case EAST -> big ? BIG_EAST : EAST;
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
            be.end().cutWires();
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
