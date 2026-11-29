package com.aerostone.create;

import com.aerostone.ConnectorBlockEntity;
import com.aerostone.SignalNetwork;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Re-speeds the shaft that runs through it: the side the shaft comes in on passes through, and the other side turns at
 * {@link GearboxSpeed#rpm} of the signal its receiver connectors read.
 */
public class SignalGearboxBlockEntity extends SplitShaftBlockEntity {
    private int signal;

    public SignalGearboxBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void initialize() {
        // read before the kinetics attach, so the first network already sees the signal
        if (level != null && !level.isClientSide) {
            int max = SignalNetwork.max(ConnectorBlockEntity.read(level, worldPosition));
            signal = max == SignalNetwork.NONE ? 0 : Math.max(0, Math.min(max, GearboxSpeed.MAX_SIGNAL));
        }
        super.initialize();
    }

    /** Called when a neighbour (a receiver connector) updates. Re-attaches the network only when the value changes. */
    public void setSignal(int value) {
        int clamped = Math.max(0, Math.min(value, GearboxSpeed.MAX_SIGNAL));
        if (clamped == signal) return;
        signal = clamped;
        detachKinetics();
        attachKinetics();
        setChanged();
    }

    @Override
    public float getRotationSpeedModifier(Direction direction) {
        if (direction == getSourceFacing()) return 1;
        float input = Math.abs(getSpeed());
        // no input means nothing to re-speed; the output stays still
        return input == 0 ? 0 : GearboxSpeed.rpm(signal) / input;
    }
}
