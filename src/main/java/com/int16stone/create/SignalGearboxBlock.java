package com.int16stone.create;

import com.int16stone.ConnectorBlockEntity;
import com.int16stone.Int16stone;
import com.int16stone.SignalNetwork;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The signal gearbox: a directional split shaft. {@code facing} is the output side, the opposite face is the input. The
 * output turns at the signal of its receiver connectors, which may sit on any face.
 */
public class SignalGearboxBlock extends DirectionalKineticBlock implements IBE<SplitShaftBlockEntity> {
    public SignalGearboxBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        if (level.isClientSide) return;
        if (level.getBlockEntity(pos) instanceof SignalGearboxBlockEntity gearbox) {
            int max = SignalNetwork.max(ConnectorBlockEntity.read(level, pos));
            gearbox.setSignal(max == SignalNetwork.NONE ? 0 : max);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Int16stone.WRENCH.get()) || player.isShiftKeyDown()) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        InteractionResult r = onWrenched(state, new UseOnContext(player, hand, hit));
        return r.consumesAction() ? ItemInteractionResult.sidedSuccess(level.isClientSide) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public Class<SplitShaftBlockEntity> getBlockEntityClass() {
        return SplitShaftBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SplitShaftBlockEntity> getBlockEntityType() {
        return CreateIntegration.SIGNAL_GEARBOX_BE.get();
    }
}
