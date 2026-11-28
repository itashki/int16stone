package com.aerostone.client;

import com.aerostone.ConnectorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

public class ConnectorRenderer implements BlockEntityRenderer<ConnectorBlockEntity> {
    private static final int SEGMENTS = 16;
    private static final float HALF = 0.03f;

    public ConnectorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(ConnectorBlockEntity be) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(ConnectorBlockEntity be) {
        // the default box is the connector's own block, so wires would be culled whenever it leaves view
        return AABB.INFINITE;
    }

    @Override
    public void render(ConnectorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        BlockPos pos = be.getBlockPos();
        for (UUID id : be.links()) {
            // shortcut: a wire is drawn only while both ends are loaded on the client; fine for 16-block wires
            if (be.uuid().compareTo(id) >= 0) continue;
            ConnectorBlockEntity far = ConnectorBlockEntity.find(be.getLevel(), id);
            if (far == null) continue;
            BlockPos other = far.getBlockPos();
            float dx = other.getX() - pos.getX(), dy = other.getY() - pos.getY(), dz = other.getZ() - pos.getZ();
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float h = (float) Math.sqrt(dx * dx + dz * dz);
            // horizontal perpendicular to the wire; X axis for a vertical wire
            float px = h < 1e-4f ? 1 : -dz / h, pz = h < 1e-4f ? 0 : dx / h;
            Matrix4f m = pose.last().pose();
            ribbon(buffers.getBuffer(RenderType.leash()), m, dx, dy, dz, len, 0, HALF, 0, packedLight);
            ribbon(buffers.getBuffer(RenderType.leash()), m, dx, dy, dz, len, px * HALF, 0, pz * HALF, packedLight);
        }
    }

    private static void ribbon(VertexConsumer vc, Matrix4f m, float dx, float dy, float dz, float len,
            float ox, float oy, float oz, int light) {
        for (int i = 0; i <= SEGMENTS; i++) {
            float t = (float) i / SEGMENTS;
            float x = 0.5f + dx * t, y = 0.5f + dy * t - 4 * t * (1 - t) * 0.05f * len, z = 0.5f + dz * t;
            vc.addVertex(m, x + ox, y + oy, z + oz).setColor(0.6f, 0.05f, 0.05f, 1f).setLight(light);
            vc.addVertex(m, x - ox, y - oy, z - oz).setColor(0.6f, 0.05f, 0.05f, 1f).setLight(light);
        }
    }
}
