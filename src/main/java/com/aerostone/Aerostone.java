package com.aerostone;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

@Mod(Aerostone.MODID)
public final class Aerostone {
    public static final String MODID = "aerostone";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);

    public static final RegistryObject<DataComponentType<GlobalPos>> LINK_START = COMPONENTS.register("link_start",
            () -> DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC).build());
    public static final RegistryObject<Item> WIRE_COIL = ITEMS.register("wire_coil",
            () -> new WireCoilItem(new Item.Properties()));

    public static final RegistryObject<ConnectorBlock> CONNECTOR = BLOCKS.register("connector",
            () -> new ConnectorBlock(BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final RegistryObject<Item> CONNECTOR_ITEM = ITEMS.register("connector",
            () -> new BlockItem(CONNECTOR.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<ConnectorBlockEntity>> CONNECTOR_BE =
            BLOCK_ENTITIES.register("connector",
                    () -> BlockEntityType.Builder.of(ConnectorBlockEntity::new, CONNECTOR.get()).build(null));

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);

    public static final RegistryObject<SignalTransmitterBlock> SIGNAL_TRANSMITTER = BLOCKS.register("signal_transmitter",
            () -> new SignalTransmitterBlock(BlockBehaviour.Properties.of().strength(1.5f)));
    public static final RegistryObject<Item> SIGNAL_TRANSMITTER_ITEM = ITEMS.register("signal_transmitter",
            () -> new BlockItem(SIGNAL_TRANSMITTER.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<SignalTransmitterBlockEntity>> SIGNAL_TRANSMITTER_BE =
            BLOCK_ENTITIES.register("signal_transmitter", () -> BlockEntityType.Builder
                    .of(SignalTransmitterBlockEntity::new, SIGNAL_TRANSMITTER.get()).build(null));
    public static final RegistryObject<MenuType<SignalMenu>> SIGNAL_MENU = MENUS.register("signal",
            () -> new MenuType<>(SignalMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final RegistryObject<SignalReceiverBlock> SIGNAL_RECEIVER = BLOCKS.register("signal_receiver",
            () -> new SignalReceiverBlock(BlockBehaviour.Properties.of().strength(1.5f)));
    public static final RegistryObject<Item> SIGNAL_RECEIVER_ITEM = ITEMS.register("signal_receiver",
            () -> new BlockItem(SIGNAL_RECEIVER.get(), new Item.Properties()));

    public Aerostone(FMLJavaModLoadingContext context) {
        IEventBus bus = context.getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        COMPONENTS.register(bus);
        MENUS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) {
                event.accept(CONNECTOR_ITEM);
                event.accept(WIRE_COIL);
                event.accept(SIGNAL_TRANSMITTER_ITEM);
                event.accept(SIGNAL_RECEIVER_ITEM);
            }
        });
    }
}
