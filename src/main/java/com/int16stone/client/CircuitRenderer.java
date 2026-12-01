package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.Circuit;
import com.int16stone.SignalCircuitBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** Draws each face's configured sign just outside the block, lit by the neighbour on that face. */
public class CircuitRenderer implements BlockEntityRenderer<SignalCircuitBlockEntity> {
    public CircuitRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(SignalCircuitBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        for (Direction d : Direction.values())
            drawSign(pose, buffers, be.sign(d), d, LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(d)));
    }

    /** Draws sign {@code sign} (a {@link Circuit.CircuitSign} ordinal) as a quad on {@code face} of the unit block at the pose origin. */
    public static void drawSign(PoseStack pose, MultiBufferSource buffers, int sign, Direction face, int light) {
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(Int16stone.MODID,
                "textures/block/circuit_sign_" + Circuit.CircuitSign.values()[sign].name().toLowerCase() + ".png");
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(tex));
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        // local +z points out of the face
        switch (face) {
            case UP -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(90));
            default -> pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        }
        PoseStack.Pose p = pose.last();
        float z = 0.505f; // clear of the block's own face, so no z-fighting
        float[][] c = {{-.5f, -.5f, 0, 1}, {.5f, -.5f, 1, 1}, {.5f, .5f, 1, 0}, {-.5f, .5f, 0, 0}};
        for (float[] v : c)
            vc.addVertex(p, v[0], v[1], z).setColor(-1).setUv(v[2], v[3]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(p, 0, 0, 1);
        pose.popPose();
    }
}
