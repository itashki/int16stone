package com.int16stone;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.phys.BlockHitResult;

/**
 * One signal gate: a plate whose posts are its ports. The output is at the front (FACING, away from whoever placed it);
 * inputs A and B are the posts in the left and right back corners, a single input is the post at the back, and a third
 * input stands at the back between the other two.
 * Post index = port index: the inputs, then the output.
 */
public class SignalGateBlock extends PostBlock {
    public final GateOp op;

    public SignalGateBlock(GateOp op, Properties properties) {
        super(properties, spots(op));
        this.op = op;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static PostSpot[] spots(GateOp op) {
        return switch (op.inputs()) {
            case 0 -> new PostSpot[] {PostSpot.FRONT};
            case 1 -> new PostSpot[] {PostSpot.BACK, PostSpot.FRONT};
            case 2 -> new PostSpot[] {PostSpot.LEFT, PostSpot.RIGHT, PostSpot.FRONT};
            default -> new PostSpot[] {PostSpot.LEFT, PostSpot.RIGHT, PostSpot.BACK, PostSpot.FRONT};
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SignalGateBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (WrenchItem.actsOnBlocks(player.getMainHandItem())) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SignalGateBlockEntity be) player.openMenu(be, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
