package com.int16stone.client;

import com.int16stone.Instrument;
import com.int16stone.InstrumentBlock;
import com.int16stone.InstrumentBlockEntity;
import com.int16stone.Int16stone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * An instrument block's wire ({@link WireRenderer}) and its two jaws, which open with the note it sounds
 * ({@link MusicOutput#openness}). The jaws are the standalone models {@code block/<id>_jaw_upper} and
 * {@code _jaw_lower}, drawn shut in a block facing north; they slide apart, up and down, into the frame round the
 * mouth, so the open mouth stays inside the block.
 */
public class InstrumentRenderer implements BlockEntityRenderer<InstrumentBlockEntity> {
    /** How far each jaw slides, in pixels, when the mouth is wide open: the upper one up, the lower one down, into the frame. */
    static final float MAX_SLIDE = 3;
    private static final ModelResourceLocation[] UPPER = new ModelResourceLocation[Instrument.values().length];
    private static final ModelResourceLocation[] LOWER = new ModelResourceLocation[Instrument.values().length];

    static {
        for (Instrument i : Instrument.values()) {
            UPPER[i.ordinal()] = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "block/" + i.id + "_jaw_upper"));
            LOWER[i.ordinal()] = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "block/" + i.id + "_jaw_lower"));
        }
    }

    /** The jaw models, for {@code ModelEvent.RegisterAdditional}. */
    static List<ModelResourceLocation> models() {
        List<ModelResourceLocation> all = new ArrayList<>(List.of(UPPER));
        all.addAll(List.of(LOWER));
        return all;
    }

    public InstrumentRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(InstrumentBlockEntity be) {
        return WireRenderer.offScreen(be);
    }

    @Override
    public AABB getRenderBoundingBox(InstrumentBlockEntity be) {
        return WireRenderer.box(be);
    }

    @Override
    public boolean shouldRender(InstrumentBlockEntity be, Vec3 camera) {
        return WireRenderer.inRange(be, camera, getViewDistance());
    }

    @Override
    public void render(InstrumentBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        WireRenderer.draw(be, partialTick, pose, buffers, light);
        if (!(be.getBlockState().getBlock() instanceof InstrumentBlock block) || block.instrument == null) return; // the casing's mouth stays shut
        // ease toward the sound's openness: quick to open, a little slower to close
        long now = System.nanoTime();
        float dt = be.mouthTime == 0 ? 0 : Math.min(0.1f, (now - be.mouthTime) / 1e9f);
        be.mouthTime = now;
        float target = MusicOutput.openness(be.getBlockPos());
        float rate = target > be.mouth ? 40 : 14;
        be.mouth += (target - be.mouth) * Math.min(1, dt * rate);
        float slide = be.mouth * MAX_SLIDE;

        var mc = Minecraft.getInstance();
        var renderer = mc.getBlockRenderer().getModelRenderer();
        var buffer = buffers.getBuffer(RenderType.cutout());
        int i = block.instrument.ordinal();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(InstrumentBlock.FACING).toYRot() + 180));
        pose.translate(-0.5, -0.5, -0.5);
        for (int jaw = 0; jaw < 2; jaw++) {
            pose.pushPose();
            pose.translate(0, (jaw == 0 ? slide : -slide) / 16f, 0);
            renderer.renderModel(pose.last(), buffer, be.getBlockState(),
                    mc.getModelManager().getModel(jaw == 0 ? UPPER[i] : LOWER[i]), 1, 1, 1, light, overlay);
            pose.popPose();
        }
        pose.popPose();
    }
}
