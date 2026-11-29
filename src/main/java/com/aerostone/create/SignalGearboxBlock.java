package com.aerostone.create;

import com.aerostone.ConnectorBlockEntity;
import com.aerostone.SignalNetwork;
import com.simibubi.create.content.kinetics.transmission.GearshiftBlock;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The signal gearbox. It reuses Create's gearshift shape and shaft behaviour, but drives the output from the signal of its
 * receiver connectors instead of from redstone.
 */
public class SignalGearboxBlock extends GearshiftBlock {
    public SignalGearboxBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        // not calling super: Create's gearshift reads redstone, this block reads the receiver connectors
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
