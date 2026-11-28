package com.aerostone;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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

/** A flat wire on one face of a block; it keeps no arms in its state, and {@code sides} works them out from the neighbours for the network search and the model. */
public class SurfaceWireBlock extends WirePipeBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    /** What lies beyond one side of a surface wire. */
    public enum Side {
        NONE, // nothing
        WIRE, // a wire on the same face
        OUTER, // round the edge of the block under this wire, onto its side face
        DROP, // down a one-block step to the wire at its foot
        INNER, // up a wall beside this wire to the wire on it
        CLIMB, // up a one-block step to the wire on top
        CONNECTOR, // a connector standing on the same face
        PIPE // a wire pipe or a connector on another face, beside this wire or in front of it
    }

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
        builder.add(COLOR, FACING);
    }

    private boolean wire(BlockState state, Direction d, BlockState other, Direction facing) {
        return other.getBlock() instanceof SurfaceWireBlock && joins(state, d, other) && other.getValue(FACING) == facing;
    }

    /** The sides of this wire that lead somewhere, worked out from the blocks within one cell of it. */
    public Map<Direction, Side> sides(BlockState state, BlockGetter level, BlockPos pos) {
        Direction f = state.getValue(FACING);
        Direction in = f.getOpposite();
        Map<Direction, Side> out = new EnumMap<>(Direction.class);
        BlockState front = level.getBlockState(pos.relative(f));
        if ((front.getBlock() instanceof ConnectorBlock
                || front.getBlock() instanceof WirePipeBlock && !(front.getBlock() instanceof SurfaceWireBlock))
                && joins(state, f, front)) {
            out.put(f, Side.PIPE);
        }
        for (Direction d : Direction.values()) {
            if (d.getAxis() == f.getAxis()) continue;
            BlockPos n = pos.relative(d);
            BlockState ns = level.getBlockState(n);
            Side side = Side.NONE;
            if (ns.getBlock() instanceof ConnectorBlock) {
                if (joins(state, d, ns)) side = ns.getValue(ConnectorBlock.FACING) == f ? Side.CONNECTOR : Side.PIPE;
            } else if (ns.getBlock() instanceof WirePipeBlock) {
                if (!joins(state, d, ns)) {
                    side = Side.NONE;
                } else if (!(ns.getBlock() instanceof SurfaceWireBlock)) {
                    side = Side.PIPE;
                } else if (ns.getValue(FACING) == f) {
                    side = Side.WIRE;
                } else if (ns.getValue(FACING) == d.getOpposite()) {
                    BlockPos under = n.relative(in);
                    if (level.getBlockState(under).isFaceSturdy(level, under, f)) side = Side.WIRE;
                }
            } else if (ns.isAir()) {
                BlockState beyond = level.getBlockState(n.relative(in));
                BlockPos here = pos.relative(in);
                if (wire(state, d, beyond, d)) {
                    side = Side.OUTER;
                } else if (wire(state, d, beyond, f) && level.getBlockState(here).isFaceSturdy(level, here, d)) {
                    side = Side.DROP;
                }
            } else if (ns.isFaceSturdy(level, n, d.getOpposite())) {
                BlockState above = level.getBlockState(pos.relative(f));
                if (wire(state, d, above, d.getOpposite())) {
                    side = Side.INNER;
                } else if (above.isAir() && wire(state, d, level.getBlockState(n.relative(f)), f)) {
                    side = Side.CLIMB;
                }
            }
            if (side != Side.NONE) out.put(d, side);
        }
        return out;
    }

    @Override
    public List<BlockPos> links(BlockState state, Level level, BlockPos pos) {
        List<BlockPos> out = new ArrayList<>();
        // shortcut: a wire beside an unloaded chunk joins nothing, fine while networks stay loaded
        if (!level.hasChunksAt(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) return out;
        Direction f = state.getValue(FACING);
        for (Map.Entry<Direction, Side> e : sides(state, level, pos).entrySet()) {
            Direction d = e.getKey();
            out.add(switch (e.getValue()) {
                case OUTER, DROP -> pos.relative(d).relative(f.getOpposite());
                case INNER -> pos.relative(f);
                case CLIMB -> pos.relative(d).relative(f);
                default -> pos.relative(d);
            });
        }
        return out;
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
                ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(FACING).get3DDataValue()];
    }
}
