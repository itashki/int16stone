package com.int16stone.client;

import com.int16stone.PlateBlock;
import com.int16stone.ReaderBlock;
import com.int16stone.SignalNetwork;
import com.int16stone.WireEnd;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A plate's wires ({@link WireRenderer}) and, on a Reader, the 16 channels drawn on the plate, full-bright like a display. */
public class PlateRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    private final Font font;

    public PlateRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        return WireRenderer.offScreen(be);
    }

    @Override
    public AABB getRenderBoundingBox(T be) {
        return be instanceof WireEnd.Host host ? WireRenderer.box(host) : new AABB(be.getBlockPos());
    }

    @Override
    public boolean shouldRender(T be, Vec3 camera) {
        return be instanceof WireEnd.Host host && WireRenderer.inRange(host, camera, getViewDistance());
    }

    @Override
    public void render(T be, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (!(be instanceof WireEnd.Host host)) return;
        WireRenderer.draw(host, partialTick, pose, buffers, packedLight);
        BlockState state = be.getBlockState();
        if (state.getBlock() instanceof ReaderBlock) table(host.ends().get(0).signals(), state, pose, buffers);
    }

    /** The reader's table lying on the plate: its top row at the far (FACING) edge, so it reads upright for whoever placed it. */
    private void table(int[] values, BlockState state, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        pose.translate(0.5, PlateBlock.PLATE / 16.0 + 0.005, 0.5);
        // turned so the page's top is at the FACING edge, then laid down: down the page runs toward the near edge
        pose.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(PlateBlock.FACING).toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(1 / 96f, 1 / 96f, 1 / 96f);
        for (int k = 0; k < SignalNetwork.CHANNELS; k++) {
            if (values[k] == SignalNetwork.NONE) continue;
            String text = String.valueOf(values[k]);
            int rgb = DyeColor.byId(k).getTextColor();
            // dark dyes get a white outline, the rest a black one, so every channel reads on the plate
            int outline = (rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255) < 300 ? 0xFFFFFFFF : 0xFF000000;
            // two columns of eight, clear of the post in the middle of the far edge
            float x = (k < 8 ? -30 : 30) - font.width(text) / 2f;
            float y = 12 * (k % 8) - 42 - 4;
            font.drawInBatch8xOutline(Component.literal(text).getVisualOrderText(), x, y, 0xFF000000 | rgb,
                    outline, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }
}
