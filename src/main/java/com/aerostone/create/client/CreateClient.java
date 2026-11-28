package com.aerostone.create.client;

import com.aerostone.create.CreateIntegration;
import com.simibubi.create.content.kinetics.transmission.SplitShaftRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client side of the signal gearbox. Called only when Create is installed. */
public final class CreateClient {
    private CreateClient() {
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // the gearbox draws its shafts with Create's split-shaft renderer
        event.registerBlockEntityRenderer(CreateIntegration.SIGNAL_GEARBOX_BE.get(), SplitShaftRenderer::new);
    }
}
