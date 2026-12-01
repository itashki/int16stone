package com.int16stone.aeronautics;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** Full cube; connectors on it carry the reading of the sensor above (see SensorReadings). Imports nothing from Simulated. */
public class SensorPedestalBlock extends Block {
    /** Tooltip rows, one lang key each: the gimbal angle to signal table, full scale 180 deg = 32767. */
    private static final String[] TABLE = {
        "block.int16stone.sensor_pedestal.table.head",
        "block.int16stone.sensor_pedestal.table.0",
        "block.int16stone.sensor_pedestal.table.45",
        "block.int16stone.sensor_pedestal.table.90",
        "block.int16stone.sensor_pedestal.table.135",
        "block.int16stone.sensor_pedestal.table.180",
        "block.int16stone.sensor_pedestal.table.negative",
    };

    public SensorPedestalBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        for (String key : TABLE) {
            tip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
    }
}
