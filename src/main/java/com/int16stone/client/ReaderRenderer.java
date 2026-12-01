package com.int16stone.client;

import com.int16stone.ConnectorBlockEntity;
import com.int16stone.SignalNetwork;
import com.int16stone.ReaderBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

/** Draws the value the reader's receivers read on its four sides, full-bright like a display. */
public class ReaderRenderer implements BlockEntityRenderer<ReaderBlockEntity> {
    private final Font font;

    public ReaderRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(ReaderBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        int[] values = ConnectorBlockEntity.read(be.getLevel(), be.getBlockPos());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-d.toYRot()));
            // 96 font units per block: a column is 6 face px (36 units) wide, clear of the mid-face connector post
            pose.translate(0, 0, 0.501);
            pose.scale(1 / 96f, -1 / 96f, 1 / 96f);
            for (int k = 0; k < SignalNetwork.CHANNELS; k++) {
                if (values[k] == SignalNetwork.NONE) continue;
                String text = String.valueOf(values[k]);
                int rgb = DyeColor.byId(k).getTextColor();
                // dark dyes get a white outline, the rest a black one, so every channel reads on the face
                int outline = (rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255) < 300 ? 0xFFFFFFFF : 0xFF000000;
                float x = (k < 8 ? -30 : 30) - font.width(text) / 2f;
                float y = 12 * (k % 8) - 42 - 4;
                font.drawInBatch8xOutline(Component.literal(text).getVisualOrderText(), x, y, 0xFF000000 | rgb,
                        outline, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            }
            pose.popPose();
        }
    }
}
