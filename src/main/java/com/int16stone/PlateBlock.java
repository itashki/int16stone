package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A 2 px plate that lies on a floor like a repeater: the body of every gate and signal device.
 * Its posts ({@link PostSpot}) are built-in connectors; this class alone, with no posts, is the Empty Gate.
 */
public class PlateBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Plate thickness and the height of a post's top, in pixels. */
    public static final int PLATE = 2, POST = 6;
    private static final VoxelShape PLATE_SHAPE = Block.box(0, 0, 0, 16, PLATE, 16);

    private final PostSpot[] spots;
    // the plate plus its posts, per quarter turn
    private final VoxelShape[] outlines = new VoxelShape[4];

    public PlateBlock(Properties properties, PostSpot... spots) {
        super(properties);
        this.spots = spots;
        for (int t = 0; t < 4; t++) {
            VoxelShape shape = PLATE_SHAPE;
            for (PostSpot spot : spots) {
                int[] p = spot.at(t);
                shape = Shapes.or(shape, Block.box(p[0] - 1, PLATE, p[1] - 1, p[0] + 1, POST, p[1] + 1));
            }
            outlines[t] = shape;
        }
    }

    public int posts() {
        return spots.length;
    }

    /** Clockwise quarter turns from north; a block without FACING never turns. */
    private static int turns(BlockState state) {
        if (!state.hasProperty(FACING)) return 0;
        return switch (state.getValue(FACING)) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /** The top of post {@code port}, in block coordinates (0-1): where its wires attach. */
    public Vec3 anchor(BlockState state, int port) {
        int[] p = spots[port].at(turns(state));
        return new Vec3(p[0] / 16.0, POST / 16.0, p[1] / 16.0);
    }

    /** The post a click at {@code local} (block coordinates) means: the nearest one, or -1 when the block has none. */
    public int postAt(BlockState state, Vec3 local) {
        return PostSpot.nearest(spots, turns(state), local.x * 16, local.z * 16);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canSupportRigidBlock(level, pos.below());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.DOWN && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return outlines[turns(state)];
    }

    // the posts are too thin to stand on or bump into
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return PLATE_SHAPE;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.hasProperty(FACING) ? state.setValue(FACING, rotation.rotate(state.getValue(FACING))) : state;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.hasProperty(FACING) ? state.rotate(mirror.getRotation(state.getValue(FACING))) : state;
    }
}
