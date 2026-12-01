package com.int16stone.create;

import com.int16stone.Int16stone;
import com.int16stone.ConnectorBlockEntity;
import com.int16stone.PostHost;
import com.int16stone.WireEnd;
import com.int16stone.SignalCircuitBlockEntity;
import com.simibubi.create.api.contraption.transformable.MovedBlockTransformerRegistries;
import com.simibubi.create.api.schematic.nbt.SafeNbtWriterRegistry;
import com.simibubi.create.api.schematic.requirement.SchematicRequirementRegistries;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * Everything the signal gearbox needs from Create. Only loaded when Create is installed: {@code Int16stone} calls
 * {@link #register} behind a {@code ModList} check, so none of these classes load without Create.
 */
public final class CreateIntegration {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Int16stone.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, Int16stone.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Int16stone.MODID);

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

    /** Signs are per face, so a rotated or mirrored print or contraption must move them with the faces (mirror first, as {@code StructureTransform.apply(BlockState)} does). */
    private static void transformCircuit(BlockEntity be, StructureTransform t) {
        if (!(be instanceof SignalCircuitBlockEntity c)) return;
        Direction[] dirs = Direction.values();
        c.circuit().remapFaces(f -> t.rotateFacing(t.mirrorFacing(dirs[f])).ordinal());
        c.syncDesign();
    }

    /** Open wires are offsets from their connector, so a rotated or mirrored print or contraption turns them with it. */
    private static void transformConnector(BlockEntity be, StructureTransform t) {
        if (be instanceof WireEnd.Host h) for (WireEnd e : h.ends()) e.transformOffsets(v -> turn(t, v));
    }

    /** Turns an offset as a block-free vector: each axis maps through its face (mirror first, then rotate). */
    private static BlockPos turn(StructureTransform t, BlockPos v) {
        Direction x = t.rotateFacing(t.mirrorFacing(Direction.EAST));
        Direction y = t.rotateFacing(t.mirrorFacing(Direction.UP));
        Direction z = t.rotateFacing(t.mirrorFacing(Direction.SOUTH));
        return new BlockPos(
                v.getX() * x.getStepX() + v.getY() * y.getStepX() + v.getZ() * z.getStepX(),
                v.getX() * x.getStepY() + v.getY() * y.getStepY() + v.getZ() * z.getStepY(),
                v.getX() * x.getStepZ() + v.getY() * y.getStepZ() + v.getZ() * z.getStepZ());
    }

    public static void register(IEventBus bus) {
        // the circuit's entity type is not bound yet here; setup runs after registration
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            MovedBlockTransformerRegistries.BLOCK_ENTITY_TRANSFORMERS.register(Int16stone.SIGNAL_CIRCUIT_BE.get(), CreateIntegration::transformCircuit);
            MovedBlockTransformerRegistries.BLOCK_ENTITY_TRANSFORMERS.register(Int16stone.CONNECTOR_BE.get(), CreateIntegration::transformConnector);
            // a plate's posts are wire ends too: the same three rules, per block entity type
            for (BlockEntityType<?> type : Int16stone.postTypes()) {
                MovedBlockTransformerRegistries.BLOCK_ENTITY_TRANSFORMERS.register(type, CreateIntegration::transformConnector);
                SchematicRequirementRegistries.BLOCK_ENTITIES.register(type, (be, state) -> {
                    java.util.List<net.minecraft.world.item.ItemStack> coils = new java.util.ArrayList<>();
                    if (be instanceof WireEnd.Host h) for (WireEnd e : h.ends()) coils.addAll(e.wireCoils());
                    return coils.isEmpty() ? ItemRequirement.NONE : new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, coils);
                });
                SafeNbtWriterRegistry.REGISTRY.register(type, (be, tag, registries) -> {
                    if (be instanceof PostHost h) h.writePrint(tag, registries);
                });
            }
            // a printed connector costs its wires' coils on top of the connector itself, as a hand build would
            SchematicRequirementRegistries.BLOCK_ENTITIES.register(Int16stone.CONNECTOR_BE.get(), (be, state) ->
                    be instanceof ConnectorBlockEntity c && !c.end().wireCoils().isEmpty()
                            ? new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, c.end().wireCoils())
                            : ItemRequirement.NONE);
            // a printed connector gets open wires only: never its UUID or links, so it does not share this one's identity
            SafeNbtWriterRegistry.REGISTRY.register(Int16stone.CONNECTOR_BE.get(), (be, tag, registries) -> {
                if (be instanceof ConnectorBlockEntity c) c.end().writeOpenWires(tag);
            });
        }));
        Int16stone.aliasOldIds(BLOCKS);
        Int16stone.aliasOldIds(ITEMS);
        Int16stone.aliasOldIds(BLOCK_ENTITIES);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().equals(Int16stone.TAB.getKey())) event.accept(SIGNAL_GEARBOX_ITEM.get());
        });
    }
}
