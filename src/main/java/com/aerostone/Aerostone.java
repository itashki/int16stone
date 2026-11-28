package com.aerostone;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;

@Mod(Aerostone.MODID)
public final class Aerostone {
    public static final String MODID = "aerostone";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);

    // A runtime index of loaded connectors per Level, on both sides; no serializer, so it lives and dies with its Level.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<UUID, ConnectorBlockEntity>>> LOADED_CONNECTORS =
            ATTACHMENTS.register("loaded_connectors",
                    () -> AttachmentType.<Map<UUID, ConnectorBlockEntity>>builder(() -> new ConcurrentHashMap<>()).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> LINK_START = COMPONENTS.register("link_start",
            () -> DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC).build());
    public static final DeferredHolder<Item, Item> WIRE_COIL = ITEMS.register("wire_coil",
            () -> new WireCoilItem(false, false, new Item.Properties()));
    public static final DeferredHolder<Item, Item> MULTI_WIRE_COIL = ITEMS.register("multi_wire_coil",
            () -> new WireCoilItem(true, false, new Item.Properties()));
    public static final DeferredHolder<Item, Item> BIG_WIRE_COIL = ITEMS.register("big_wire_coil",
            () -> new WireCoilItem(true, true, new Item.Properties()));
    public static final DeferredHolder<Item, Item> WIRE_CUTTER = ITEMS.register("wire_cutter",
            () -> new WireCutterItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Block, ConnectorBlock> DISPATCHER_CONNECTOR = BLOCKS.register("dispatcher_connector",
            () -> new ConnectorBlock(ConnectorType.DISPATCHER, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> DISPATCHER_CONNECTOR_ITEM = ITEMS.register("dispatcher_connector",
            () -> new BlockItem(DISPATCHER_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredHolder<Block, ConnectorBlock> RELAY_CONNECTOR = BLOCKS.register("relay_connector",
            () -> new ConnectorBlock(ConnectorType.RELAY, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> RELAY_CONNECTOR_ITEM = ITEMS.register("relay_connector",
            () -> new BlockItem(RELAY_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredHolder<Block, ConnectorBlock> RECEIVER_CONNECTOR = BLOCKS.register("receiver_connector",
            () -> new ConnectorBlock(ConnectorType.RECEIVER, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> RECEIVER_CONNECTOR_ITEM = ITEMS.register("receiver_connector",
            () -> new BlockItem(RECEIVER_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredHolder<Block, ConnectorBlock> BIG_WIRE_CONNECTOR = BLOCKS.register("big_wire_connector",
            () -> new ConnectorBlock(ConnectorType.BIG, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> BIG_WIRE_CONNECTOR_ITEM = ITEMS.register("big_wire_connector",
            () -> new BlockItem(BIG_WIRE_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConnectorBlockEntity>> CONNECTOR_BE =
            BLOCK_ENTITIES.register("connector",
                    () -> BlockEntityType.Builder.of(ConnectorBlockEntity::new,
                            DISPATCHER_CONNECTOR.get(), RELAY_CONNECTOR.get(), RECEIVER_CONNECTOR.get(),
                            BIG_WIRE_CONNECTOR.get()).build(null));

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredHolder<Block, SignalEmitterBlock> SIGNAL_EMITTER = BLOCKS.register("signal_emitter",
            () -> new SignalEmitterBlock(BlockBehaviour.Properties.of().strength(1.5f)));
    public static final DeferredHolder<Item, Item> SIGNAL_EMITTER_ITEM = ITEMS.register("signal_emitter",
            () -> new BlockItem(SIGNAL_EMITTER.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalEmitterBlockEntity>> SIGNAL_EMITTER_BE =
            BLOCK_ENTITIES.register("signal_emitter", () -> BlockEntityType.Builder
                    .of(SignalEmitterBlockEntity::new, SIGNAL_EMITTER.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<SignalMenu>> SIGNAL_MENU = MENUS.register("signal",
            () -> new MenuType<>(SignalMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<Block, SignalReaderRelayBlock> SIGNAL_READER_RELAY = BLOCKS.register("signal_reader_relay",
            () -> new SignalReaderRelayBlock(BlockBehaviour.Properties.of().strength(1.5f)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalReaderRelayBlockEntity>> SIGNAL_READER_RELAY_BE =
            BLOCK_ENTITIES.register("signal_reader_relay", () -> BlockEntityType.Builder
                    .of(SignalReaderRelayBlockEntity::new, SIGNAL_READER_RELAY.get()).build(null));
    public static final DeferredHolder<Item, Item> SIGNAL_READER_RELAY_ITEM = ITEMS.register("signal_reader_relay",
            () -> new BlockItem(SIGNAL_READER_RELAY.get(), new Item.Properties()));

    public static final DeferredHolder<Block, Block> SIGNAL_RELAY = BLOCKS.register("signal_relay",
            () -> new Block(BlockBehaviour.Properties.of().strength(1.5f)));
    public static final DeferredHolder<Item, Item> SIGNAL_RELAY_ITEM = ITEMS.register("signal_relay",
            () -> new BlockItem(SIGNAL_RELAY.get(), new Item.Properties()));

    public static final DeferredHolder<Block, SignalDecoderBlock> SIGNAL_DECODER = BLOCKS.register("signal_decoder",
            () -> new SignalDecoderBlock(BlockBehaviour.Properties.of().strength(1.5f)));
    public static final DeferredHolder<Item, Item> SIGNAL_DECODER_ITEM = ITEMS.register("signal_decoder",
            () -> new BlockItem(SIGNAL_DECODER.get(), new Item.Properties()));

    public static final DeferredHolder<Block, WirePipeBlock> WIRE_PIPE = BLOCKS.register("wire_pipe",
            () -> new WirePipeBlock(false, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> WIRE_PIPE_ITEM = ITEMS.register("wire_pipe",
            () -> new WireBlockItem(WIRE_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<Block, WirePipeBlock> MULTI_WIRE_PIPE = BLOCKS.register("multi_wire_pipe",
            () -> new WirePipeBlock(true, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> MULTI_WIRE_PIPE_ITEM = ITEMS.register("multi_wire_pipe",
            () -> new BlockItem(MULTI_WIRE_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<Block, SurfaceWireBlock> SURFACE_WIRE = BLOCKS.register("surface_wire",
            () -> new SurfaceWireBlock(false, BlockBehaviour.Properties.of().instabreak().noCollission().noOcclusion()));
    public static final DeferredHolder<Item, Item> SURFACE_WIRE_ITEM = ITEMS.register("surface_wire",
            () -> new WireBlockItem(SURFACE_WIRE.get(), new Item.Properties()));
    public static final DeferredHolder<Block, SurfaceWireBlock> MULTI_SURFACE_WIRE = BLOCKS.register("multi_surface_wire",
            () -> new SurfaceWireBlock(true, BlockBehaviour.Properties.of().instabreak().noCollission().noOcclusion()));
    public static final DeferredHolder<Item, Item> MULTI_SURFACE_WIRE_ITEM = ITEMS.register("multi_surface_wire",
            () -> new BlockItem(MULTI_SURFACE_WIRE.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WireBlockEntity>> WIRE_BE =
            BLOCK_ENTITIES.register("wire", () -> BlockEntityType.Builder.of(WireBlockEntity::new,
                    WIRE_PIPE.get(), MULTI_WIRE_PIPE.get(), SURFACE_WIRE.get(), MULTI_SURFACE_WIRE.get()).build(null));

    public Aerostone(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(ConnectorBlockEntity::useOnWire);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        COMPONENTS.register(bus);
        ATTACHMENTS.register(bus);
        MENUS.register(bus);
        // the signal gearbox needs Create; without it the block, item and entity type do not exist
        if (ModList.get().isLoaded("create")) com.aerostone.create.CreateIntegration.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) {
                event.accept(DISPATCHER_CONNECTOR_ITEM.get());
                event.accept(RELAY_CONNECTOR_ITEM.get());
                event.accept(RECEIVER_CONNECTOR_ITEM.get());
                event.accept(BIG_WIRE_CONNECTOR_ITEM.get());
                for (DyeColor c : DyeColor.values()) event.accept(WireCoilItem.coil(c.getId()));
                event.accept(MULTI_WIRE_COIL.get());
                event.accept(BIG_WIRE_COIL.get());
                event.accept(WIRE_CUTTER.get());
                event.accept(SIGNAL_EMITTER_ITEM.get());
                event.accept(SIGNAL_READER_RELAY_ITEM.get());
                event.accept(SIGNAL_RELAY_ITEM.get());
                event.accept(SIGNAL_DECODER_ITEM.get());
                for (DyeColor c : DyeColor.values()) event.accept(WireBlockItem.stack(WIRE_PIPE_ITEM.get(), c));
                event.accept(MULTI_WIRE_PIPE_ITEM.get());
                for (DyeColor c : DyeColor.values()) event.accept(WireBlockItem.stack(SURFACE_WIRE_ITEM.get(), c));
                event.accept(MULTI_SURFACE_WIRE_ITEM.get());
            }
        });
    }
}
