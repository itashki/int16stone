package com.int16stone;

import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Punch Card Reader and Writer: a plate with posts that holds one card. CARD shows whether a card is in (the model
 * draws it, tinted with the card's colour). A click opens the menu with the card slot.
 */
public class CardDeviceBlock extends PostBlock {
    public static final BooleanProperty CARD = BooleanProperty.create("card");
    /** Reader posts: the pins, then the output at the front. */
    public static final PostSpot[] READER = {PostSpot.LEFT, PostSpot.RIGHT, PostSpot.BACK, PostSpot.CENTRE, PostSpot.FRONT};
    /** Writer posts: the input, then the pins. */
    public static final PostSpot[] WRITER = {PostSpot.BACK, PostSpot.LEFT, PostSpot.RIGHT};

    private final boolean reader;
    private final BiFunction<BlockPos, BlockState, BlockEntity> entity;

    public CardDeviceBlock(Properties properties, boolean reader, BiFunction<BlockPos, BlockState, BlockEntity> entity) {
        super(properties, reader ? READER : WRITER);
        this.reader = reader;
        this.entity = entity;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CARD, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CARD);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return entity.apply(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (WrenchItem.keepsClick(player)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CardDeviceBlockEntity be)
            player.openMenu(be, buf -> buf.writeBoolean(reader));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide && !moved && !state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CardDeviceBlockEntity be) {
            ItemStack card = be.dropCard();
            if (!card.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), card);
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
