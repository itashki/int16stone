package com.aerostone;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A solid wire; its arms are its connections (see {@code joins}); a multi pipe carries every channel. */
public class WirePipeBlock extends PipeBlock {
    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);

    protected final boolean multi;

    public WirePipeBlock(boolean multi, Properties properties) {
        super(0.1875f, properties);
        this.multi = multi;
        // any() starts every boolean at true, so each arm is set
        registerDefaultState(stateDefinition.any().setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false)
                .setValue(WEST, false).setValue(UP, false).setValue(DOWN, false).setValue(COLOR, WireCoilItem.DEFAULT_COLOR));
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        return simpleCodec(p -> new WirePipeBlock(multi, p));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, COLOR);
    }

    public int channel(BlockState state) {
        return multi ? SignalNetwork.MULTI : state.getValue(COLOR).getId();
    }

    protected boolean joins(BlockState state, Direction d, BlockState neighbor) {
        if (neighbor.getBlock() instanceof ConnectorBlock c) return !multi || c.type() == ConnectorType.RELAY;
        // the same block only, so pipes never join surface wires and colours meet multi wires only through a relay
        return neighbor.is(this) && channel(neighbor) == channel(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction d, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        return state.setValue(PROPERTY_BY_DIRECTION.get(d), joins(state, d, neighbor));
    }

    protected BlockState withArms(BlockState state, BlockPlaceContext ctx) {
        // BlockItem applies the colour only after placing, and the arms must be worked out for it
        BlockState colored = ctx.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY)
                .apply(state);
        return updateFromNeighbourShapes(colored, ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return withArms(defaultBlockState(), ctx);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (multi || !(stack.getItem() instanceof DyeItem dye) || dye.getDyeColor() == state.getValue(COLOR)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, updateFromNeighbourShapes(state.setValue(COLOR, dye.getDyeColor()), level, pos),
                    Block.UPDATE_ALL);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
