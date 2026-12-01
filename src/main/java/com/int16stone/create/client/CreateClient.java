package com.int16stone.create.client;

import com.int16stone.create.CreateIntegration;
import com.simibubi.create.content.kinetics.transmission.SplitShaftRenderer;
import com.simibubi.create.content.kinetics.transmission.SplitShaftVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client side of the signal gearbox. Called only when Create is installed. */
public final class CreateClient {
    private CreateClient() {
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // the gearbox draws its shafts with Create's split-shaft renderer
        event.registerBlockEntityRenderer(CreateIntegration.SIGNAL_GEARBOX_BE.get(), SplitShaftRenderer::new);
    }

    /** Flywheel draws the shafts when it is on; the renderer above is the fallback. Call after registries fill. */
    public static void registerVisuals() {
        SimpleBlockEntityVisualizer.builder(CreateIntegration.SIGNAL_GEARBOX_BE.get())
                .factory(SplitShaftVisual::new).skipVanillaRender(be -> true).apply();
    }
}
