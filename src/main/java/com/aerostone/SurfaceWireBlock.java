package com.aerostone;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Flat wires on the faces of one cell, like vanilla multiface blocks: property {@code d} (the inherited pipe booleans) means a wire lies on
 * the cell's {@code d} side, and its facing is {@code d.getOpposite()}. {@code sides} works out each face's neighbours for the network search and the model.
 */
public class SurfaceWireBlock extends WirePipeBlock {
    /** What lies beyond one side of a surface wire. */
    public enum Side {
        NONE, // nothing
        WIRE, // a wire on the same face of the next cell
        OUTER, // round the edge of the block under this wire, onto its side face
        INNER, // another wire in this very cell (an inside corner), no link
        CONNECTOR, // a connector standing on the same face
        PIPE // a wire pipe or a connector on another face, beside this wire or in front of it
    }

    // indexed by Direction.get3DDataValue() of the face's side: down, up, north, south, west, east
    private static final VoxelShape[] SHAPES = {
        Block.box(0, 0, 0, 16, 2, 16), Block.box(0, 14, 0, 16, 16, 16),
        Block.box(0, 0, 0, 16, 16, 2), Block.box(0, 0, 14, 16, 16, 16),
        Block.box(0, 0, 0, 2, 16, 16), Block.box(14, 0, 0, 16, 16, 16)};

    public SurfaceWireBlock(boolean multi, Properties properties) {
        super(multi, properties);
        registerDefaultState(defaultBlockState().setValue(DOWN, true));
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        return simpleCodec(p -> new SurfaceWireBlock(multi, p));
    }

    private static boolean face(BlockState state, Direction side) {
        return state.getValue(PROPERTY_BY_DIRECTION.get(side));
    }

    /** True when the block beside {@code pos} on {@code side} can carry a wire. */
    private static boolean supported(BlockGetter level, BlockPos pos, Direction side) {
        BlockPos attached = pos.relative(side);
        return level.getBlockState(attached).isFaceSturdy(level, attached, side.getOpposite());
    }

    private static boolean cut(BlockGetter level, BlockPos pos, Direction d, BlockPos far, Direction back) {
        return WireBlockEntity.isCut(level, pos, d) || WireBlockEntity.isCut(level, far, back);
    }

    private boolean wire(BlockState state, Direction d, BlockState other, Direction facing) {
        return other.getBlock() instanceof SurfaceWireBlock && joins(state, d, other) && face(other, facing.getOpposite());
    }

    /** For each wire of this cell, by facing, the sides that lead somewhere, worked out from the blocks within one cell of it. */
    public Map<Direction, Map<Direction, Side>> sides(BlockState state, BlockGetter level, BlockPos pos) {
        return sides(state, level, pos, false);
    }

    /** As {@code sides}; with {@code ignoreCuts} the sides a cut stops are listed too. */
    private Map<Direction, Map<Direction, Side>> sides(BlockState state, BlockGetter level, BlockPos pos, boolean ignoreCuts) {
        Map<Direction, Map<Direction, Side>> all = new EnumMap<>(Direction.class);
        for (Direction wall : Direction.values()) {
            if (!face(state, wall)) continue;
            Direction f = wall.getOpposite();
            Map<Direction, Side> out = new EnumMap<>(Direction.class);
            all.put(f, out);
            BlockState front = level.getBlockState(pos.relative(f));
            if ((front.getBlock() instanceof ConnectorBlock
                    || front.getBlock() instanceof WirePipeBlock && !(front.getBlock() instanceof SurfaceWireBlock))
                    && joins(state, f, front)) {
                if (ignoreCuts || !cut(level, pos, f, pos.relative(f), f.getOpposite())) out.put(f, Side.PIPE);
            }
            for (Direction d : Direction.values()) {
                if (d.getAxis() == f.getAxis()) continue;
                if (face(state, d)) {
                    out.put(d, Side.INNER);
                    continue;
                }
                BlockPos n = pos.relative(d);
                BlockState ns = level.getBlockState(n);
                Side side = Side.NONE;
                if (ns.getBlock() instanceof ConnectorBlock) {
                    if (joins(state, d, ns)) side = ns.getValue(ConnectorBlock.FACING) == f ? Side.CONNECTOR : Side.PIPE;
                } else if (ns.getBlock() instanceof SurfaceWireBlock) {
                    if (wire(state, d, ns, f)) side = Side.WIRE;
                } else if (ns.getBlock() instanceof WirePipeBlock) {
                    if (joins(state, d, ns)) side = Side.PIPE;
                } else if (ns.isAir() && wire(state, d, level.getBlockState(n.relative(wall)), d)) {
                    side = Side.OUTER;
                }
                BlockPos far = side == Side.OUTER ? n.relative(wall) : n;
                // the far wire's side leading back: d.getOpposite() beside, f round an outside corner
                if (side != Side.NONE && (ignoreCuts || !cut(level, pos, d, far, side == Side.OUTER ? f : d.getOpposite()))) out.put(d, side);
            }
        }
        return all;
    }

    @Override
    public List<End> ends(BlockState state, BlockGetter level, BlockPos pos, Direction d) {
        List<End> out = new ArrayList<>();
        for (Map.Entry<Direction, Map<Direction, Side>> face : sides(state, level, pos, true).entrySet()) {
            Side side = face.getValue().get(d);
            if (side == null || side == Side.INNER) continue;
            // round an outside corner the far wire lies on the next block's side face and leads back by this wire's facing
            out.add(side == Side.OUTER
                    ? new End(pos.relative(d).relative(face.getKey().getOpposite()), face.getKey())
                    : new End(pos.relative(d), d.getOpposite()));
        }
        return out;
    }

    @Override
    public int aim(BlockState state, double x, double y, double z, int face) {
        int mask = 0;
        for (Direction d : Direction.values()) if (face(state, d)) mask |= 1 << d.get3DDataValue();
        return WireAim.surface(x, y, z, mask);
    }

    @Override
    public List<BlockPos> links(BlockState state, Level level, BlockPos pos) {
        List<BlockPos> out = new ArrayList<>();
        // shortcut: a wire beside an unloaded chunk joins nothing, fine while networks stay loaded
        if (!level.hasChunksAt(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) return out;
        // shortcut: all faces of a cell are one node, so opposite faces always join; per-face nodes if two separate wires in one cell are ever needed
        for (Map.Entry<Direction, Map<Direction, Side>> face : sides(state, level, pos).entrySet()) {
            for (Map.Entry<Direction, Side> e : face.getValue().entrySet()) {
                if (e.getValue() == Side.INNER) continue;
                BlockPos to = e.getValue() == Side.OUTER
                        ? pos.relative(e.getKey()).relative(face.getKey().getOpposite()) : pos.relative(e.getKey());
                if (!out.contains(to)) out.add(to);
            }
        }
        return out;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        BlockState cell = ctx.getLevel().getBlockState(pos);
        // the colour of a fresh cell is applied by the item after placing
        BlockState base = cell.is(this) ? cell : defaultBlockState().setValue(DOWN, false);
        for (Direction d : ctx.getNearestLookingDirections()) {
            if (!face(base, d) && supported(ctx.getLevel(), pos, d)) return base.setValue(PROPERTY_BY_DIRECTION.get(d), true);
        }
        return null;
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        ItemStack stack = ctx.getItemInHand();
        if (!stack.is(asItem()) || WireBlockItem.color(stack) != state.getValue(COLOR)) return false;
        for (Direction d : Direction.values()) {
            if (!face(state, d) && supported(ctx.getLevel(), ctx.getClickedPos(), d)) return true;
        }
        return false;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (face(state, d) && supported(level, pos, d)) return true;
        }
        return false;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction d, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        if (!face(state, d) || supported(level, pos, d)) return state;
        BlockState left = state.setValue(PROPERTY_BY_DIRECTION.get(d), false);
        // an empty cell becomes air, and its loot drops every face; updateFromNeighbourShapes also tries candidate states, which must not drop
        if (!canSurvive(left, level, pos)) return Blocks.AIR.defaultBlockState();
        if (level instanceof Level l && level.getBlockState(pos) == state) {
            Block.popResource(l, pos, WireBlockItem.stack(asItem(), state.getValue(COLOR)));
        }
        return left;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        VoxelShape shape = Shapes.empty();
        for (Direction d : Direction.values()) {
            if (face(state, d)) shape = Shapes.or(shape, SHAPES[d.get3DDataValue()]);
        }
        return shape;
    }
}
