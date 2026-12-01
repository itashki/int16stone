package com.aerostone.client;

import com.aerostone.Aerostone;
import com.aerostone.WireCoilItem;
import com.aerostone.ConnectorBlockEntity;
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

@EventBusSubscriber(modid = Aerostone.MODID, value = Dist.CLIENT)
public class AerostoneClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Aerostone.CONNECTOR_BE.get(), ConnectorRenderer::new);
        event.registerBlockEntityRenderer(Aerostone.READER_BE.get(), ReaderRenderer::new);
        event.registerBlockEntityRenderer(Aerostone.SIGNAL_CIRCUIT_BE.get(), CircuitRenderer::new);
        if (ModList.get().isLoaded("create")) com.aerostone.create.client.CreateClient.registerRenderers(event);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        if (ModList.get().isLoaded("create")) event.enqueueWork(com.aerostone.create.client.CreateClient::registerVisuals);
    }

    // layer 1 is the wire on the spool
    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 1
                ? FastColor.ARGB32.opaque(WireCoilItem.color(stack).getTextureDiffuseColor()) : -1,
                Aerostone.WIRE_COILS.stream().map(h -> h.get()).toArray(net.minecraft.world.item.Item[]::new));
    }

    // Like leather armour: tint only the grayscale body (layer 0); an undyed card keeps its texture.
    @SubscribeEvent
    public static void registerCardColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? net.minecraft.world.item.component.DyedItemColor.getOrDefault(stack, -1) : -1,
                Aerostone.PUNCH_CARD.get());
    }

    // Vanilla's pickBlock never fires for a wire in open air, so take the middle-click before it does.
    @SubscribeEvent
    public static void pickWire(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        ConnectorBlockEntity.Hit hit = ConnectorBlockEntity.pick(mc.player);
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
        if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_PARTICLES) WirePreview.render(event);
        ReaderHud.highlight(event);
    }

    @SubscribeEvent
    public static void readerTick(ClientTickEvent.Post event) {
        ReaderHud.onTick(event);
    }

    @SubscribeEvent
    public static void drawReader(RenderGuiEvent.Post event) {
        ReaderHud.onRender(event);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(Aerostone.SIGNAL_MENU.get(), SignalScreen::new);
        event.register(Aerostone.SIGNAL_GATE_MENU.get(), SignalGateScreen::new);
        event.register(Aerostone.SIGNAL_CIRCUIT_MENU.get(), SignalCircuitScreen::new);
        event.register(Aerostone.PUNCH_CARD_TABLE_MENU.get(), PunchCardTableScreen::new);
    }
}
