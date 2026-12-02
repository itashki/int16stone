package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * The Drafting Table: opens a screen that exports the held Circuit Blueprint to a file or imports a file onto it.
 * A desk with a tilted drawing board; FACING is the side its user stands at, toward whoever placed it.
 */
public class DraftingTableBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    // the frame and shelf, the back legs' tops and the tilted board in three steps (north-facing; see art/drafting_table.bbmodel)
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);
    static {
        VoxelShape north = Shapes.or(Block.box(2, 0, 2, 14, 9, 14), Block.box(2, 9, 12, 14, 12, 14),
                Block.box(1, 8, 1, 15, 11, 6), Block.box(1, 10, 6, 15, 13, 11), Block.box(1, 12, 11, 15, 15, 15));
        for (Direction d : Direction.Plane.HORIZONTAL) SHAPES.put(d, turn(north, d));
    }

    /** {@code shape} (built facing north) turned to face {@code facing}, as the blockstate's y rotation turns the model. */
    private static VoxelShape turn(VoxelShape shape, Direction facing) {
        VoxelShape out = Shapes.empty();
        for (var b : shape.toAabbs()) {
            double x1 = b.minX, z1 = b.minZ, x2 = b.maxX, z2 = b.maxZ;
            for (int i = 0; i < ((facing.get2DDataValue() + 2) & 3); i++) { // north is 2: turn 0, east 3: turn 1, south 0: 2, west 1: 3
                double nx1 = 1 - z2, nz1 = x1, nx2 = 1 - z1, nz2 = x2;
                x1 = nx1; z1 = nz1; x2 = nx2; z2 = nz2;
            }
            out = Shapes.or(out, Shapes.box(x1, b.minY, z1, x2, b.maxY, z2));
        }
        return out;
    }

    public DraftingTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) player.openMenu(new SimpleMenuProvider((id, inv, p) ->
                new DraftingTableMenu(id, ContainerLevelAccess.create(level, pos), pos), Component.translatable("block.int16stone.drafting_table")), pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
