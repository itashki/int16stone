package com.int16stone;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;

@Mod(Int16stone.MODID)
public final class Int16stone {
    public static final String MODID = "int16stone";
    public static final String OLD_MODID = "aerostone";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MODID);

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);

    // A runtime index of loaded wire ends (connectors and plates' posts) per Level, on both sides; no serializer, so it lives and dies with its Level.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ConnectorIndex<WireEnd>>> LOADED_CONNECTORS =
            ATTACHMENTS.register("loaded_connectors",
                    () -> AttachmentType.<ConnectorIndex<WireEnd>>builder(() -> new ConnectorIndex<>()).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> LINK_START = COMPONENTS.register("link_start",
            () -> DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC).build());
    /** Which end of the block at LINK_START a pending wire starts on; absent for the first (a connector's only) end. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LINK_PORT = COMPONENTS.register("link_port",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.intRange(0, 15))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    /** A blueprint's saved circuit design (see SignalCircuitBlockEntity.card); absent on an empty blueprint. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.nbt.CompoundTag>> CIRCUIT_DESIGN = COMPONENTS.register("circuit",
            () -> DataComponentType.<net.minecraft.nbt.CompoundTag>builder().persistent(net.minecraft.nbt.CompoundTag.CODEC)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG).build());
    // 16 coloured coils, indexed by DyeColor.getId(); the old single wire_coil loads as black
    public static final List<DeferredHolder<Item, Item>> WIRE_COILS = Arrays.stream(DyeColor.values())
            .map(c -> ITEMS.<Item>register(c.getName() + "_wire_coil", () -> new WireCoilItem(c, false, new Item.Properties())))
            .toList();
    static {
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(MODID, "wire_coil"),
                ResourceLocation.fromNamespaceAndPath(MODID, "black_wire_coil"));
    }
    public static final DeferredHolder<Item, Item> MULTI_WIRE_COIL = ITEMS.register("multi_wire_coil",
            () -> new WireCoilItem(null, false, new Item.Properties()));
    public static final DeferredHolder<Item, Item> BIG_WIRE_COIL = ITEMS.register("big_wire_coil",
            () -> new WireCoilItem(null, true, new Item.Properties()));
    public static final DeferredHolder<Item, Item> WIRE_CUTTER = ITEMS.register("wire_cutter",
            () -> new WireCutterItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> WRENCH = ITEMS.register("wrench",
            () -> new WrenchItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> CIRCUIT_BLUEPRINT = ITEMS.register("circuit_blueprint",
            () -> new CircuitBlueprintItem(null, new Item.Properties()));
    // 16 dyed blueprints, indexed by DyeColor.getId(); the dye recipes (KeepBlueprintRecipe) keep a saved design
    public static final List<DeferredHolder<Item, Item>> DYED_BLUEPRINTS = Arrays.stream(DyeColor.values())
            .map(c -> ITEMS.<Item>register(c.getName() + "_circuit_blueprint", () -> new CircuitBlueprintItem(c, new Item.Properties())))
            .toList();
    static {
        // Circuit Blueprints were Punch Cards; old items keep loading
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(MODID, "punch_card"), ResourceLocation.fromNamespaceAndPath(MODID, "circuit_blueprint"));
        for (DyeColor c : DyeColor.values())
            ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(MODID, c.getName() + "_punch_card"),
                    ResourceLocation.fromNamespaceAndPath(MODID, c.getName() + "_circuit_blueprint"));
    }
    private static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, MODID);
    static {
        RECIPE_SERIALIZERS.register("keep_blueprint", () -> KeepBlueprintRecipe.SERIALIZER);
    }
    public static final DeferredHolder<Item, Item> PORTABLE_READER = ITEMS.register("portable_signal_reader",
            () -> new PortableReaderItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Block, ConnectorBlock> CONNECTOR = BLOCKS.register("connector",
            () -> new ConnectorBlock(false, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> CONNECTOR_ITEM = ITEMS.register("connector",
            () -> new BlockItem(CONNECTOR.get(), new Item.Properties()));
    public static final DeferredHolder<Block, ConnectorBlock> BIG_WIRE_CONNECTOR = BLOCKS.register("big_wire_connector",
            () -> new ConnectorBlock(true, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()));
    public static final DeferredHolder<Item, Item> BIG_WIRE_CONNECTOR_ITEM = ITEMS.register("big_wire_connector",
            () -> new BlockItem(BIG_WIRE_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConnectorBlockEntity>> CONNECTOR_BE =
            BLOCK_ENTITIES.register("connector", () -> BlockEntityType.Builder
                    .of(ConnectorBlockEntity::new, CONNECTOR.get(), BIG_WIRE_CONNECTOR.get()).build(null));

    /** The Signal Contact only does something a wire cannot when contacts sit on different Sable sub-levels, so it exists only with Sable. */
    public static final boolean HAS_CONTACT = ModList.get().isLoaded("sable");
    // null without Sable
    public static final DeferredHolder<Block, SignalContactBlock> SIGNAL_CONTACT = !HAS_CONTACT ? null : BLOCKS.register("signal_contact",
            () -> new SignalContactBlock(BlockBehaviour.Properties.of().strength(1.5f).requiresCorrectToolForDrops()
                    // like the lamp: an occluding block has no light inside, so its sockets would be drawn black
                    .noOcclusion()
                    .lightLevel(s -> s.getValue(SignalContactBlock.CONNECTED) ? 4 : 0)));
    public static final DeferredHolder<Item, Item> SIGNAL_CONTACT_ITEM = !HAS_CONTACT ? null : ITEMS.register("signal_contact",
            () -> new BlockItem(SIGNAL_CONTACT.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalContactBlockEntity>> SIGNAL_CONTACT_BE = !HAS_CONTACT ? null :
            BLOCK_ENTITIES.register("signal_contact", () -> BlockEntityType.Builder
                    .of(SignalContactBlockEntity::new, SIGNAL_CONTACT.get()).build(null));

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);

    // Gates and signal devices are plates: they lie on a floor like a repeater, and their posts are built-in connectors.
    private static BlockBehaviour.Properties plate() {
        return BlockBehaviour.Properties.of().strength(0.5f).pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY);
    }

    private static DeferredHolder<Item, Item> item(DeferredHolder<Block, ? extends Block> block) {
        return ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
    }

    public static final DeferredHolder<Block, SignalEmitterBlock> SIGNAL_EMITTER = BLOCKS.register("signal_emitter",
            () -> new SignalEmitterBlock(plate()));
    public static final DeferredHolder<Item, Item> SIGNAL_EMITTER_ITEM = item(SIGNAL_EMITTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalEmitterBlockEntity>> SIGNAL_EMITTER_BE =
            BLOCK_ENTITIES.register("signal_emitter", () -> BlockEntityType.Builder
                    .of(SignalEmitterBlockEntity::new, SIGNAL_EMITTER.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<SignalMenu>> SIGNAL_MENU = MENUS.register("signal",
            () -> new MenuType<>(SignalMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<Block, ReaderBlock> READER = BLOCKS.register("reader", () -> new ReaderBlock(plate()));
    public static final DeferredHolder<Item, Item> READER_ITEM = item(READER);
    public static final DeferredHolder<Block, SignalDecoderBlock> SIGNAL_DECODER = BLOCKS.register("signal_decoder",
            () -> new SignalDecoderBlock(plate()));
    public static final DeferredHolder<Item, Item> SIGNAL_DECODER_ITEM = item(SIGNAL_DECODER);
    public static final DeferredHolder<Block, RedstoneEncoderBlock> REDSTONE_ENCODER = BLOCKS.register("redstone_encoder",
            () -> new RedstoneEncoderBlock(plate()));
    public static final DeferredHolder<Item, Item> REDSTONE_ENCODER_ITEM = item(REDSTONE_ENCODER);
    // the plates that keep nothing but their posts
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PostBlockEntity>> POST_BE =
            BLOCK_ENTITIES.register("post", () -> BlockEntityType.Builder.of(PostBlockEntity::new,
                    READER.get(), SIGNAL_DECODER.get(), REDSTONE_ENCODER.get()).build(null));

    public static final DeferredHolder<Block, BlockEncoderBlock> BLOCK_ENCODER = BLOCKS.register("block_encoder",
            () -> new BlockEncoderBlock(plate()));
    public static final DeferredHolder<Item, Item> BLOCK_ENCODER_ITEM = item(BLOCK_ENCODER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEncoderBlockEntity>> BLOCK_ENCODER_BE =
            BLOCK_ENTITIES.register("block_encoder", () -> BlockEntityType.Builder
                    .of(BlockEncoderBlockEntity::new, BLOCK_ENCODER.get()).build(null));

    // the Empty Gate: a plate with no posts and no block entity
    public static final DeferredHolder<Block, PlateBlock> SIGNAL_GATE = BLOCKS.register("signal_gate", () -> new PlateBlock(plate()));
    public static final DeferredHolder<Item, Item> SIGNAL_GATE_ITEM = item(SIGNAL_GATE);
    // one block and item per op, all sharing SIGNAL_GATE_BE
    public static final List<DeferredHolder<Block, SignalGateBlock>> GATES = Arrays.stream(GateOp.values())
            .map(op -> BLOCKS.register(op.id(), () -> new SignalGateBlock(op, plate()))).toList();
    public static final List<DeferredHolder<Item, Item>> GATE_ITEMS = GATES.stream().map(Int16stone::item).toList();
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalGateBlockEntity>> SIGNAL_GATE_BE =
            BLOCK_ENTITIES.register("signal_gate", () -> BlockEntityType.Builder.of(SignalGateBlockEntity::new,
                    GATES.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<Block, SignalLampBlock> SIGNAL_LAMP = BLOCKS.register("signal_lamp",
            () -> new SignalLampBlock(BlockBehaviour.Properties.of().strength(0.3f).sound(net.minecraft.world.level.block.SoundType.GLASS)
                    .noOcclusion().lightLevel(s -> s.getValue(SignalLampBlock.LIGHT))));
    public static final DeferredHolder<Item, Item> SIGNAL_LAMP_ITEM = item(SIGNAL_LAMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalLampBlockEntity>> SIGNAL_LAMP_BE =
            BLOCK_ENTITIES.register("signal_lamp", () -> BlockEntityType.Builder
                    .of(SignalLampBlockEntity::new, SIGNAL_LAMP.get()).build(null));

    /** The 16 instrument blocks, in {@link Instrument} order, and their items. */
    public static final List<DeferredHolder<Block, InstrumentBlock>> INSTRUMENTS = Arrays.stream(Instrument.values())
            .map(i -> BLOCKS.register(i.id, () -> new InstrumentBlock(i, BlockBehaviour.Properties.of().strength(0.8f)
                    .sound(SoundType.WOOD).noOcclusion()))).toList();
    public static final List<DeferredHolder<Item, Item>> INSTRUMENT_ITEMS = INSTRUMENTS.stream().map(Int16stone::item).toList();
    /** The blank instrument, cut into any instrument on a stonecutter; its pin takes a wire but it does nothing. */
    public static final DeferredHolder<Block, InstrumentCasingBlock> INSTRUMENT_CASING = BLOCKS.register("instrument_casing",
            () -> new InstrumentCasingBlock(BlockBehaviour.Properties.of().strength(0.8f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<Item, Item> INSTRUMENT_CASING_ITEM = item(INSTRUMENT_CASING);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InstrumentBlockEntity>> INSTRUMENT_BE =
            BLOCK_ENTITIES.register("instrument", () -> BlockEntityType.Builder.of(InstrumentBlockEntity::new,
                    java.util.stream.Stream.concat(INSTRUMENTS.stream(), java.util.stream.Stream.of(INSTRUMENT_CASING))
                            .map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    /** Every block entity type whose posts hold wires: the wire renderer and Create's schematic hooks cover each. */
    public static List<BlockEntityType<? extends BlockEntity>> postTypes() {
        return List.of(SIGNAL_GATE_BE.get(), SIGNAL_EMITTER_BE.get(), BLOCK_ENCODER_BE.get(), POST_BE.get(), SIGNAL_LAMP_BE.get(),
                CARD_READER_BE.get(), CARD_WRITER_BE.get(), INSTRUMENT_BE.get());
    }

    public static final DeferredHolder<Block, SignalCircuitBlock> SIGNAL_CIRCUIT = BLOCKS.register("signal_circuit",
            () -> new SignalCircuitBlock(BlockBehaviour.Properties.of().strength(1.5f)));
    public static final DeferredHolder<Item, Item> SIGNAL_CIRCUIT_ITEM = ITEMS.register("signal_circuit",
            () -> new BlockItem(SIGNAL_CIRCUIT.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SignalCircuitBlockEntity>> SIGNAL_CIRCUIT_BE =
            BLOCK_ENTITIES.register("signal_circuit", () -> BlockEntityType.Builder
                    .of(SignalCircuitBlockEntity::new, SIGNAL_CIRCUIT.get()).build(null));

    // the client reads the gate's pos from the buffer and takes the op from the block there
    public static final DeferredHolder<MenuType<?>, MenuType<SignalGateMenu>> SIGNAL_GATE_MENU = MENUS.register("signal_gate",
            // a gate broken while its open-menu packet was on the way is no gate any more; a cast would disconnect the client
            () -> IMenuTypeExtension.create((id, inv, buf) -> new SignalGateMenu(id, new SimpleContainerData(SignalGateMenu.SLOTS),
                    ContainerLevelAccess.NULL, inv.player.level().getBlockState(buf.readBlockPos()).getBlock() instanceof SignalGateBlock g ? g.op : GateOp.ADD)));

    public static final DeferredHolder<MenuType<?>, MenuType<SignalCircuitMenu>> SIGNAL_CIRCUIT_MENU = MENUS.register("signal_circuit",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new SignalCircuitMenu(id, ContainerLevelAccess.NULL, buf.readBlockPos(), inv.player)));

    // Punch Cards: a sequence of int16 signals. The ids punch_card and <color>_punch_card are taken by the blueprint aliases.
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CardSignals>> CARD_SIGNALS = COMPONENTS.register("card_signals",
            () -> DataComponentType.<CardSignals>builder().persistent(CardSignals.CODEC).networkSynchronized(CardSignals.STREAM_CODEC).build());
    public static final DeferredHolder<Item, Item> PUNCH_CARD = ITEMS.register("signal_punch_card",
            () -> new PunchCardItem(PunchCard.CARD, null, new Item.Properties()));
    public static final DeferredHolder<Item, Item> PUNCH_TAPE = ITEMS.register("punch_tape",
            () -> new PunchCardItem(PunchCard.TAPE, null, new Item.Properties()));
    // 16 dyed cards and tapes each, indexed by DyeColor.getId(); the dye recipes (KeepBlueprintRecipe) keep the signals
    public static final List<DeferredHolder<Item, Item>> DYED_PUNCH_CARDS = Arrays.stream(DyeColor.values())
            .map(c -> ITEMS.<Item>register(c.getName() + "_signal_punch_card", () -> new PunchCardItem(PunchCard.CARD, c, new Item.Properties())))
            .toList();
    public static final List<DeferredHolder<Item, Item>> DYED_PUNCH_TAPES = Arrays.stream(DyeColor.values())
            .map(c -> ITEMS.<Item>register(c.getName() + "_punch_tape", () -> new PunchCardItem(PunchCard.TAPE, c, new Item.Properties())))
            .toList();
    public static final DeferredHolder<MenuType<?>, MenuType<HeldCardMenu>> PUNCH_CARD_TABLE_MENU = MENUS.register("punch_card_table",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new HeldCardMenu(Int16stone.PUNCH_CARD_TABLE_MENU.get(), id, ContainerLevelAccess.NULL, Int16stone.PUNCH_CARD_TABLE)));
    public static final DeferredHolder<MenuType<?>, MenuType<HeldCardMenu>> PUNCH_CARD_ARCHIVE_MENU = MENUS.register("punch_card_archive",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new HeldCardMenu(Int16stone.PUNCH_CARD_ARCHIVE_MENU.get(), id, ContainerLevelAccess.NULL, Int16stone.PUNCH_CARD_ARCHIVE)));
    public static final DeferredHolder<Block, CardDeskBlock> PUNCH_CARD_TABLE = BLOCKS.register("punch_card_table",
            () -> new CardDeskBlock(BlockBehaviour.Properties.of().strength(2.5f).noOcclusion(), CardDeskBlock.TABLE, PUNCH_CARD_TABLE_MENU));
    public static final DeferredHolder<Item, Item> PUNCH_CARD_TABLE_ITEM = item(PUNCH_CARD_TABLE);
    public static final DeferredHolder<Block, CardDeskBlock> PUNCH_CARD_ARCHIVE = BLOCKS.register("punch_card_archive",
            () -> new CardDeskBlock(BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD).noOcclusion(),
                    CardDeskBlock.ARCHIVE, PUNCH_CARD_ARCHIVE_MENU));
    public static final DeferredHolder<Item, Item> PUNCH_CARD_ARCHIVE_ITEM = item(PUNCH_CARD_ARCHIVE);
    public static final DeferredHolder<Block, CardDeviceBlock> PUNCH_CARD_READER = BLOCKS.register("punch_card_reader",
            () -> new CardDeviceBlock(plate(), true, CardReaderBlockEntity::new));
    public static final DeferredHolder<Item, Item> PUNCH_CARD_READER_ITEM = item(PUNCH_CARD_READER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CardReaderBlockEntity>> CARD_READER_BE =
            BLOCK_ENTITIES.register("punch_card_reader", () -> BlockEntityType.Builder.of(CardReaderBlockEntity::new, PUNCH_CARD_READER.get()).build(null));
    public static final DeferredHolder<Block, CardDeviceBlock> PUNCH_CARD_WRITER = BLOCKS.register("punch_card_writer",
            () -> new CardDeviceBlock(plate(), false, CardWriterBlockEntity::new));
    public static final DeferredHolder<Item, Item> PUNCH_CARD_WRITER_ITEM = item(PUNCH_CARD_WRITER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CardWriterBlockEntity>> CARD_WRITER_BE =
            BLOCK_ENTITIES.register("punch_card_writer", () -> BlockEntityType.Builder.of(CardWriterBlockEntity::new, PUNCH_CARD_WRITER.get()).build(null));
    // the client takes reader or writer from the flag the server writes after the menu
    public static final DeferredHolder<MenuType<?>, MenuType<CardDeviceMenu>> CARD_DEVICE_MENU = MENUS.register("punch_card_device",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new CardDeviceMenu(id, inv, buf.readBoolean())));
    public static final DeferredHolder<Block, DraftingTableBlock> DRAFTING_TABLE = BLOCKS.register("drafting_table",
            () -> new DraftingTableBlock(BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<Item, Item> DRAFTING_TABLE_ITEM = ITEMS.register("drafting_table",
            () -> new BlockItem(DRAFTING_TABLE.get(), new Item.Properties()));
    public static final DeferredHolder<MenuType<?>, MenuType<DraftingTableMenu>> DRAFTING_TABLE_MENU = MENUS.register("drafting_table",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new DraftingTableMenu(id, ContainerLevelAccess.NULL, buf.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<SignalLampMenu>> SIGNAL_LAMP_MENU = MENUS.register("signal_lamp",
            () -> new MenuType<>(SignalLampMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // items are added by BuildCreativeModeTabContentsEvent listeners, so CreateIntegration can add the gearbox
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("int16stone",
            () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.int16stone"))
                    .icon(() -> new ItemStack(CONNECTOR_ITEM.get())).build());

    /** Aliases every old-namespace id to its entry so old saves load. Call before register(bus). */
    public static void aliasOldIds(DeferredRegister<?> register) {
        for (var e : register.getEntries()) {
            String path = e.getId().getPath();
            register.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_MODID, path), ResourceLocation.fromNamespaceAndPath(MODID, path));
        }
    }

    public Int16stone(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Int16stoneConfig.SPEC);
        container.registerConfig(ModConfig.Type.SERVER, Int16stoneConfig.SERVER_SPEC);
        NeoForge.EVENT_BUS.addListener(WireEnd::useOnWire);
        NeoForge.EVENT_BUS.addListener(WrenchItem::onItemJoin);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> SignalContactBlockEntity.forget(e.getLevel()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> Uploads.forget(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> {
            if (!e.getLevel().isClientSide) WireEnd.tickShadows(e.getLevel());
        });
        ITEMS.addAlias(ResourceLocation.fromNamespaceAndPath(OLD_MODID, "wire_coil"),
                ResourceLocation.fromNamespaceAndPath(MODID, "black_wire_coil"));
        aliasOldIds(BLOCKS);
        aliasOldIds(ITEMS);
        aliasOldIds(BLOCK_ENTITIES);
        aliasOldIds(COMPONENTS);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        BLOCK_ENTITIES.register(bus);
        COMPONENTS.register(bus);
        RECIPE_SERIALIZERS.register(bus);
        ATTACHMENTS.register(bus);
        MENUS.register(bus);
        bus.addListener(CircuitEditPayload::register);
        bus.addListener(CircuitLivePayload::register);
        bus.addListener(InstrumentNotePayload::register);
        bus.addListener(CircuitDesignPayload::register);
        bus.addListener(BlueprintUploadPayload::register);
        bus.addListener(CardUploadPayload::register);
        // hoppers and other automation reach a card device's slot
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, CARD_READER_BE.get(), (be, side) -> be.items);
            e.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, CARD_WRITER_BE.get(), (be, side) -> be.items);
        });
        // the signal gearbox needs Create; without it the block, item and entity type do not exist
        if (ModList.get().isLoaded("create")) com.int16stone.create.CreateIntegration.register(bus);
        // the sensor pedestal needs Simulated (Create Aeronautics)
        if (ModList.get().isLoaded("simulated")) com.int16stone.aeronautics.AeronauticsIntegration.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().equals(TAB.getKey())) {
                event.accept(CONNECTOR_ITEM.get());
                event.accept(BIG_WIRE_CONNECTOR_ITEM.get());
                if (HAS_CONTACT) event.accept(SIGNAL_CONTACT_ITEM.get());
                for (var coil : WIRE_COILS) event.accept(coil.get());
                event.accept(MULTI_WIRE_COIL.get());
                event.accept(BIG_WIRE_COIL.get());
                event.accept(WIRE_CUTTER.get());
                event.accept(WRENCH.get());
                event.accept(CIRCUIT_BLUEPRINT.get());
                for (var blueprint : DYED_BLUEPRINTS) event.accept(blueprint.get());
                event.accept(DRAFTING_TABLE_ITEM.get());
                event.accept(PUNCH_CARD.get());
                for (var card : DYED_PUNCH_CARDS) event.accept(card.get());
                event.accept(PUNCH_TAPE.get());
                for (var tape : DYED_PUNCH_TAPES) event.accept(tape.get());
                event.accept(PUNCH_CARD_TABLE_ITEM.get());
                event.accept(PUNCH_CARD_ARCHIVE_ITEM.get());
                event.accept(PUNCH_CARD_WRITER_ITEM.get());
                event.accept(PUNCH_CARD_READER_ITEM.get());
                event.accept(SIGNAL_EMITTER_ITEM.get());
                event.accept(READER_ITEM.get());
                event.accept(PORTABLE_READER.get());
                event.accept(SIGNAL_DECODER_ITEM.get());
                event.accept(REDSTONE_ENCODER_ITEM.get());
                event.accept(BLOCK_ENCODER_ITEM.get());
                event.accept(SIGNAL_GATE_ITEM.get());
                for (var gate : GATE_ITEMS) event.accept(gate.get());
                event.accept(SIGNAL_CIRCUIT_ITEM.get());
                event.accept(SIGNAL_LAMP_ITEM.get());
                event.accept(INSTRUMENT_CASING_ITEM.get());
                for (var instrument : INSTRUMENT_ITEMS) event.accept(instrument.get());
            }
        });
    }
}
