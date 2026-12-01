package com.aerostone.aeronautics;

import com.aerostone.Aerostone;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The sensor pedestal. {@code Aerostone} calls {@link #register} only when Simulated is installed. */
public final class AeronauticsIntegration {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Aerostone.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, Aerostone.MODID);

    public static final DeferredHolder<Block, SensorPedestalBlock> SENSOR_PEDESTAL = BLOCKS.register("sensor_pedestal",
            () -> new SensorPedestalBlock(BlockBehaviour.Properties.of().strength(0.5f)));
    public static final DeferredHolder<Item, Item> SENSOR_PEDESTAL_ITEM = ITEMS.register("sensor_pedestal",
            () -> new BlockItem(SENSOR_PEDESTAL.get(), new Item.Properties()));

    private AeronauticsIntegration() {
    }

    public static void register(IEventBus bus) {
        Aerostone.aliasOldIds(BLOCKS);
        Aerostone.aliasOldIds(ITEMS);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().equals(Aerostone.TAB.getKey())) event.accept(SENSOR_PEDESTAL_ITEM.get());
        });
    }
}
