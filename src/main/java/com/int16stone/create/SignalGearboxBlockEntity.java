package com.int16stone.create;

import com.int16stone.ConnectorBlockEntity;
import com.int16stone.SignalNetwork;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A directional split shaft. The input face (opposite {@code facing}) passes the shaft through; the output face
 * ({@code facing}) turns at {@link GearboxSpeed#rpm} of the signal, whatever the input's direction.
 */
public class SignalGearboxBlockEntity extends SplitShaftBlockEntity {
    /** The raw max signal, unclamped: the clamp lives in {@link GearboxSpeed}. */
    private int signal;

    public SignalGearboxBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void initialize() {
        // read before the kinetics attach, so the first network already sees the signal
        if (level != null && !level.isClientSide) {
            int max = SignalNetwork.max(ConnectorBlockEntity.read(level, worldPosition));
            signal = max == SignalNetwork.NONE ? 0 : max;
        }
        super.initialize();
    }

    /**
     * Called when a neighbour (a receiver connector) updates. Re-attaches the network only when the output RPM changes.
     * shortcut: each change costs downstream blocks flicker score 10 (Create pops a block over 128, decay 1 per tick), so
     * a signal changing faster than once per 10 ticks for long breaks them; add a rate limit if a fast source appears.
     */
    public void setSignal(int value) {
        boolean sameRpm = GearboxSpeed.rpm(value) == GearboxSpeed.rpm(signal);
        signal = value;
        if (sameRpm) return;
        detachKinetics();
        attachKinetics();
        setChanged();
        sendData();
    }

    @Override
    public float getRotationSpeedModifier(Direction face) {
        if (!hasSource()) return 0;
        Direction source = getSourceFacing();
        if (face == source) return 1;
        Direction output = getBlockState().getValue(SignalGearboxBlock.FACING);
        // rotation entering the output face passes nothing back to the input
        if (source != output.getOpposite() || face != output) return 0;
        float input = getTheoreticalSpeed(); // getSpeed() is 0 while overstressed or frozen
        return input == 0 ? 0 : GearboxSpeed.rpm(signal) * output.getAxisDirection().getStep() / input;
    }

    @Override
    protected void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(compound, registries, clientPacket);
        compound.putInt("Signal", signal);
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(compound, registries, clientPacket);
        signal = compound.getInt("Signal");
    }
}
