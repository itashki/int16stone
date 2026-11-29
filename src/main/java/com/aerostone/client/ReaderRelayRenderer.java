package com.aerostone.client;

import com.aerostone.ConnectorBlockEntity;
import com.aerostone.SignalNetwork;
import com.aerostone.SignalReaderRelayBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/** Draws the value the reader relay's receivers read on its four sides, full-bright like a display. */
public class ReaderRelayRenderer implements BlockEntityRenderer<SignalReaderRelayBlockEntity> {
    private final Font font;

    public ReaderRelayRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(SignalReaderRelayBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        int max = SignalNetwork.max(ConnectorBlockEntity.read(be.getLevel(), be.getBlockPos()));
        String text = max == SignalNetwork.NONE ? "-" : String.valueOf(max);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-d.toYRot()));
            // just outside the face, above its centre where a mid-face connector can't hide it
            pose.translate(0, 0.3, 0.501);
            pose.scale(1 / 32f, -1 / 32f, 1 / 32f);
            font.drawInBatch(text, -font.width(text) / 2f, -4, 0xFFFFFFFF, false, pose.last().pose(), buffers,
                    Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }
}
