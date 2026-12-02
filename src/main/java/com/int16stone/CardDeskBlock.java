package com.int16stone;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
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

/**
 * A block whose screen works on the Punch Card in the player's main hand: the Punch Card Table (a desk with a
 * keypunch, the editor) and the Punch Card Archive (a card cabinet, files). FACING is toward whoever placed it.
 */
public class CardDeskBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** The Punch Card Table: the desk top, the keypunch and four legs; the same from every side. */
    public static final VoxelShape TABLE = Shapes.or(Block.box(0, 10, 0, 16, 12, 16), Block.box(2, 12, 2, 14, 16, 14),
            Block.box(1, 0, 1, 3, 10, 3), Block.box(13, 0, 1, 15, 10, 3), Block.box(1, 0, 13, 3, 10, 15), Block.box(13, 0, 13, 15, 10, 15));
    /** The Punch Card Archive facing north: the cabinet, its open upper drawer and the shut lower drawer's front (art/Models.java). */
    public static final VoxelShape ARCHIVE = Shapes.or(Block.box(0, 0, 5, 16, 16, 16), Block.box(1, 9, 0, 15, 15, 5), Block.box(1, 1, 4, 15, 7, 5));

    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
    private final Supplier<MenuType<HeldCardMenu>> menu;

    /** {@code north}: the outline facing north. */
    public CardDeskBlock(Properties properties, VoxelShape north, Supplier<MenuType<HeldCardMenu>> menu) {
        super(properties);
        this.menu = menu;
        for (Direction d : Direction.Plane.HORIZONTAL) shapes.put(d, turn(north, d));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** {@code shape} (built facing north) turned to face {@code facing}, as the blockstate's y rotation turns the model. */
    static VoxelShape turn(VoxelShape shape, Direction facing) {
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
        return shapes.get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) player.openMenu(new SimpleMenuProvider((id, inv, p) ->
                new HeldCardMenu(menu.get(), id, ContainerLevelAccess.create(level, pos), () -> this), getName()));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
