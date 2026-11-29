package com.aerostone.client;

import com.aerostone.Aerostone;
import com.aerostone.WireCoilItem;
import net.minecraft.util.FastColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Aerostone.MODID, value = Dist.CLIENT)
public class AerostoneClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Aerostone.CONNECTOR_BE.get(), ConnectorRenderer::new);
        event.registerBlockEntityRenderer(Aerostone.SIGNAL_READER_RELAY_BE.get(), ReaderRelayRenderer::new);
        if (ModList.get().isLoaded("create")) com.aerostone.create.client.CreateClient.registerRenderers(event);
    }

    // layer 1 is the wire on the spool; Step 7 paints it, until then nothing visibly changes
    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 1
                ? FastColor.ARGB32.opaque(WireCoilItem.color(stack).getTextureDiffuseColor()) : -1,
                Aerostone.WIRE_COIL.get());
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(Aerostone.SIGNAL_MENU.get(), SignalScreen::new);
    }
}
