package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.WireCoilItem;
import com.int16stone.WireEnd;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = Int16stone.MODID, value = Dist.CLIENT)
public class Int16stoneClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Int16stone.CONNECTOR_BE.get(), ConnectorRenderer::new);
        event.registerBlockEntityRenderer(Int16stone.SIGNAL_CIRCUIT_BE.get(), CircuitRenderer::new);
        // every plate draws its own wires: a wire is drawn by its lower-UUID end, whatever block that end is on
        for (var type : Int16stone.postTypes()) {
            if (type != Int16stone.INSTRUMENT_BE.get()) event.registerBlockEntityRenderer(type, PlateRenderer::new);
        }
        event.registerBlockEntityRenderer(Int16stone.INSTRUMENT_BE.get(), InstrumentRenderer::new);
        // not a post type (Create's schematic hooks skip it), but its wires are drawn the same way
        if (Int16stone.HAS_CONTACT) event.registerBlockEntityRenderer(Int16stone.SIGNAL_CONTACT_BE.get(), PlateRenderer::new);
        if (ModList.get().isLoaded("create")) com.int16stone.create.client.CreateClient.registerRenderers(event);
    }

    @SubscribeEvent
    public static void registerReelModel(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        event.register(ConnectorRenderer.REEL_MODEL);
        InstrumentRenderer.models().forEach(event::register);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        com.int16stone.InstrumentBlock.sink = MusicOutput::note;
        if (ModList.get().isLoaded("create")) event.enqueueWork(com.int16stone.create.client.CreateClient::registerVisuals);
    }

    // layer 1 is the wire on the spool, in the colour the hanging wire is drawn in
    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 1
                ? FastColor.ARGB32.opaque(WireCoilItem.muted(WireCoilItem.color(stack).getTextureDiffuseColor())) : -1,
                Int16stone.WIRE_COILS.stream().map(h -> h.get()).toArray(net.minecraft.world.item.Item[]::new));
    }

    // Tint only the grayscale body (layer 0) with the blueprint's dye colour; the undyed blueprint keeps its texture.
    @SubscribeEvent
    public static void registerBlueprintColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 && stack.getItem() instanceof com.int16stone.CircuitBlueprintItem blueprint
                ? FastColor.ARGB32.opaque(blueprint.color().getTextureDiffuseColor()) : -1,
                Int16stone.DYED_BLUEPRINTS.stream().map(h -> h.get()).toArray(net.minecraft.world.item.Item[]::new));
    }

    // a punch card's or tape's body (layer 0) takes its dye colour, an undyed one the colour of plain card
    @SubscribeEvent
    public static void registerCardColors(RegisterColorHandlersEvent.Item event) {
        var items = new java.util.ArrayList<net.minecraft.world.item.Item>(java.util.List.of(Int16stone.PUNCH_CARD.get(), Int16stone.PUNCH_TAPE.get()));
        for (var h : Int16stone.DYED_PUNCH_CARDS) items.add(h.get());
        for (var h : Int16stone.DYED_PUNCH_TAPES) items.add(h.get());
        event.register((stack, layer) -> layer == 0 ? FastColor.ARGB32.opaque(com.int16stone.PunchCardItem.color(stack)) : -1,
                items.toArray(net.minecraft.world.item.Item[]::new));
    }

    // the card in a Punch Card Reader or Writer (tintindex 0) is drawn in its colour
    @SubscribeEvent
    public static void registerCardDeviceColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, getter, pos, tint) -> tint == 0 && getter != null && pos != null
                && getter.getBlockEntity(pos) instanceof com.int16stone.CardDeviceBlockEntity device
                ? FastColor.ARGB32.opaque(device.color()) : -1, Int16stone.PUNCH_CARD_READER.get(), Int16stone.PUNCH_CARD_WRITER.get());
    }

    // the lamp's five full sides (tintindex 0) take the colour its pins read
    @SubscribeEvent
    public static void registerLampColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, getter, pos, tint) -> tint == 0 && getter != null && pos != null
                && getter.getBlockEntity(pos) instanceof com.int16stone.SignalLampBlockEntity lamp
                ? FastColor.ARGB32.opaque(lamp.color()) : -1, Int16stone.SIGNAL_LAMP.get());
    }

    private static boolean pickPressed;

    @SubscribeEvent
    public static void pickMouse(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre event) {
        if (event.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyPickItem.matchesMouse(event.getButton())) pickPressed = true;
    }

    @SubscribeEvent
    public static void pickKey(net.neoforged.neoforge.client.event.InputEvent.Key event) {
        if (event.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyPickItem.matches(event.getKey(), event.getScanCode())) pickPressed = true;
    }

    // Vanilla's pickBlock never fires for a wire in open air, so take the middle-click before it does.
    @SubscribeEvent
    public static void pickWire(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        // only after a press of the pick key: looking for the aimed wire goes through every loaded wire end
        if (!pickPressed) return;
        pickPressed = false;
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        WireEnd.Hit hit = WireEnd.pick(mc.player);
        if (hit == null) return;
        ItemStack stack = WireCoilItem.coil(hit.channel());
        Inventory inv = mc.player.getInventory();
        while (mc.options.keyPickItem.consumeClick()) {
            if (mc.player.getAbilities().instabuild) {
                inv.setPickedItem(stack);
                mc.gameMode.handleCreativeModeItemAdd(mc.player.getMainHandItem(), 36 + inv.selected);
            } else {
                int slot = inv.findSlotMatchingItem(stack);
                if (slot == -1) continue;
                if (Inventory.isHotbarSlot(slot)) inv.selected = slot;
                else mc.gameMode.handlePickItem(slot);
            }
        }
    }

    @SubscribeEvent
    public static void previewWire(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            WirePreview.render(event);
            ReaderHud.renderPosts(event);
            ContactSparks.render(event);
        }
    }

    @SubscribeEvent
    public static void readerTick(ClientTickEvent.Post event) {
        ReaderHud.onTick(event);
        MusicOutput.tick();
    }

    @SubscribeEvent
    public static void drawReader(RenderGuiEvent.Post event) {
        ReaderHud.onRender(event);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(Int16stone.SIGNAL_MENU.get(), SignalScreen::new);
        event.register(Int16stone.SIGNAL_GATE_MENU.get(), SignalGateScreen::new);
        event.register(Int16stone.SIGNAL_CIRCUIT_MENU.get(), SignalCircuitScreen::new);
        event.register(Int16stone.DRAFTING_TABLE_MENU.get(), DraftingTableScreen::new);
        event.register(Int16stone.SIGNAL_LAMP_MENU.get(), SignalLampScreen::new);
        event.register(Int16stone.CARD_DEVICE_MENU.get(), CardDeviceScreen::new);
        event.register(Int16stone.PUNCH_CARD_TABLE_MENU.get(), PunchCardTableScreen::new);
        event.register(Int16stone.PUNCH_CARD_ARCHIVE_MENU.get(), PunchCardArchiveScreen::new);
    }
}
