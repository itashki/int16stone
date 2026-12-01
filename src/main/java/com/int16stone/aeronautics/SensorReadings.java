package com.int16stone.aeronautics;

import com.int16stone.SignalNetwork;
import dev.simulated_team.simulated.content.blocks.altitude_sensor.AltitudeSensorBlockEntity;
import dev.simulated_team.simulated.content.blocks.gimbal_sensor.GimbalSensorBlockEntity;
import dev.simulated_team.simulated.content.blocks.lasers.optical_sensor.OpticalSensorBlock;
import dev.simulated_team.simulated.content.blocks.lasers.optical_sensor.OpticalSensorBlockEntity;
import dev.simulated_team.simulated.content.blocks.velocity_sensor.VelocitySensorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** The only class that imports Simulated: the full-range reading of the sensor above a pedestal. */
public final class SensorReadings {
    private SensorReadings() {}

    /** Reading for a connector on {@code face} of the pedestal at {@code pedestal}, or NONE without a supported sensor. */
    public static int read(Level level, BlockPos pedestal, Direction face) {
        BlockPos pos = pedestal.above();
        if (!level.isLoaded(pos)) return SignalNetwork.NONE;
        var be = level.getBlockEntity(pos);
        if (be instanceof GimbalSensorBlockEntity g)
            return SensorScale.gimbal(face.getStepX(), face.getStepZ(), g.getXAngle(), g.getZAngle());
        if (be instanceof VelocitySensorBlockEntity v)
            return SensorScale.full(v.getAdjustedVelocity(), v.getMaxSpeed().getValue());
        if (be instanceof AltitudeSensorBlockEntity a) return SensorScale.full(a.getValue(), 1);
        if (be instanceof OpticalSensorBlockEntity o) {
            if (!level.getBlockState(pos).getValue(OpticalSensorBlock.POWERED)) return 0;
            return SensorScale.full(o.getRaycastLength() - o.getRayDistance(), o.getRaycastLength());
        }
        return SignalNetwork.NONE;
    }
}
