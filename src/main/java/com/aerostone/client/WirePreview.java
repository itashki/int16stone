package com.aerostone.client;

import com.aerostone.Aerostone;
import com.aerostone.ConnectorBlock;
import com.aerostone.WireCoilItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The wire a held coil would place: from the pending first connector to the aimed one, red when it cannot be placed. */
final class WirePreview {
    private WirePreview() {}

    static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = mc.player.getItemInHand(hand);
            GlobalPos start = stack.get(Aerostone.LINK_START.get());
            if (!(stack.getItem() instanceof WireCoilItem coil) || start == null || !start.dimension().equals(mc.level.dimension())) continue;
            Vec3 from = Vec3.atCenterOf(start.pos());
            Vec3 to;
            boolean ok = false;
            if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos p = hit.getBlockPos();
                boolean connector = mc.level.getBlockState(p).getBlock() instanceof ConnectorBlock;
                to = connector ? Vec3.atCenterOf(p) : hit.getLocation();
                ok = connector && !p.equals(start.pos()) && !coil.tooFar(mc.level, start.pos(), p)
                        && !WireCoilItem.blocked(mc.level, start.pos(), p);
            } else {
                to = mc.player.getEyePosition().add(mc.player.getViewVector(1).scale(3));
            }
            Vec3 d = to.subtract(from);
            float len = (float) d.length();
            float h = (float) Math.sqrt(d.x * d.x + d.z * d.z);
            float px = h < 1e-4f ? 1 : (float) (-d.z / h), pz = h < 1e-4f ? 0 : (float) (d.x / h);
            int channel = ok ? coil.channel() : -1;
            Vec3 cam = event.getCamera().getPosition();
            var pose = event.getPoseStack();
            pose.pushPose();
            // the ribbon is drawn relative to a block corner (it adds 0.5)
            pose.translate(start.pos().getX() - cam.x, start.pos().getY() - cam.y, start.pos().getZ() - cam.z);
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            float half = 0.03f;
            var vc = buffers.getBuffer(RenderType.leash());
            var m = pose.last().pose();
            ConnectorRenderer.ribbon(vc, m, (float) d.x, (float) d.y, (float) d.z, len, 0, half, 0, new Vec3(0, -1, 0), LightTexture.FULL_BRIGHT, channel);
            ConnectorRenderer.ribbon(vc, m, (float) d.x, (float) d.y, (float) d.z, len, px * half, 0, pz * half, new Vec3(0, -1, 0), LightTexture.FULL_BRIGHT, channel);
            buffers.endBatch(RenderType.leash());
            pose.popPose();
            return;
        }
    }
}
