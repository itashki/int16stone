package com.int16stone.create;

import com.int16stone.ConnectorBlockEntity;
import com.int16stone.SignalNetwork;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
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
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // the clicked face is the output, so the input touches the clicked block
        return defaultBlockState().setValue(FACING, context.getClickedFace());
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
    public Class<SplitShaftBlockEntity> getBlockEntityClass() {
        return SplitShaftBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SplitShaftBlockEntity> getBlockEntityType() {
        return CreateIntegration.SIGNAL_GEARBOX_BE.get();
    }
}
