package com.aerostone.client;

import com.aerostone.Aerostone;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Aerostone.MODID, value = Dist.CLIENT)
public class AerostoneClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Aerostone.CONNECTOR_BE.get(), ConnectorRenderer::new);
        event.registerBlockEntityRenderer(Aerostone.SIGNAL_READER_RELAY_BE.get(), ReaderRelayRenderer::new);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(Aerostone.SIGNAL_MENU.get(), SignalScreen::new);
    }
}
