package com.aerostone.create;

import com.aerostone.Aerostone;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * Everything the signal gearbox needs from Create. Only loaded when Create is installed: {@code Aerostone} calls
 * {@link #register} behind a {@code ModList} check, so none of these classes load without Create.
 */
public final class CreateIntegration {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Aerostone.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, Aerostone.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Aerostone.MODID);

    public static final DeferredHolder<Block, SignalGearboxBlock> SIGNAL_GEARBOX = BLOCKS.register("signal_gearbox",
            () -> new SignalGearboxBlock(BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> SIGNAL_GEARBOX_ITEM = ITEMS.register("signal_gearbox",
            () -> new BlockItem(SIGNAL_GEARBOX.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalGearboxBlockEntity>> SIGNAL_GEARBOX_BE =
            BLOCK_ENTITIES.register("signal_gearbox", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new SignalGearboxBlockEntity(beType(), pos, state),
                    SIGNAL_GEARBOX.get()).build(null));

    private CreateIntegration() {
    }

    // a method, not the field: the entity type's own supplier cannot name the field it initialises
    private static BlockEntityType<?> beType() {
        return SIGNAL_GEARBOX_BE.get();
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) event.accept(SIGNAL_GEARBOX_ITEM.get());
        });
    }
}
