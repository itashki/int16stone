package com.int16stone.client;

import com.int16stone.SignalContactBlockEntity;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** The arc between two paired Signal Contacts whose pads do not quite touch: a jagged full-bright ribbon, new every 2 ticks. */
final class ContactSparks {
    private static final double MIN_GAP = 0.05;
    private static final int POINTS = 6;

    private ContactSparks() {}

    static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        Matrix4f m = event.getPoseStack().last().pose();
        for (SignalContactBlockEntity c : SignalContactBlockEntity.loaded(mc.level)) {
            BlockPos other = c.partner();
            // each pair once, from its lower position
            if (other == null || c.getBlockPos().compareTo(other) >= 0
                    || !(mc.level.getBlockEntity(other) instanceof SignalContactBlockEntity o)) continue;
            Vec3 a = pad(c, partialTick), d = pad(o, partialTick).subtract(a);
            double len = d.length();
            if (len < MIN_GAP || !a.closerThan(cam, 64)) continue;
            Random random = new Random(c.getBlockPos().asLong() * 31 + mc.level.getGameTime() / 2);
            // the ends stay on the pads; the points between stray up to a third of the gap
            Vec3[] points = new Vec3[POINTS + 1];
            for (int i = 0; i <= POINTS; i++) {
                double stray = i == 0 || i == POINTS ? 0 : len / 3;
                points[i] = a.subtract(cam).add(d.scale((double) i / POINTS)).add((random.nextDouble() - 0.5) * stray,
                        (random.nextDouble() - 0.5) * stray, (random.nextDouble() - 0.5) * stray);
            }
            // flat toward the camera: a cyan glow, then the white core over it
            Vec3 side = d.cross(a.subtract(cam)).normalize().scale(Math.min(1, len * 4)); // thinner across a short gap
            ribbon(buffers.getBuffer(RenderType.leash()), m, points, side.scale(0.03), 0xFF58D0E6);
            buffers.endBatch(RenderType.leash()); // leash is a connected strip: end it so ribbons do not join
            ribbon(buffers.getBuffer(RenderType.leash()), m, points, side.scale(0.012), 0xFFFFFFFF);
            buffers.endBatch(RenderType.leash());
        }
    }

    /** The pad's centre in world space, by the sub-level's render pose so the arc stays on a moving ship's pad. */
    private static Vec3 pad(SignalContactBlockEntity c, float partialTick) {
        Vec3 p = Vec3.atCenterOf(c.getBlockPos()).add(Vec3.atLowerCornerOf(c.facing().getNormal()).scale(0.5));
        ClientSubLevelAccess sub = SableCompanion.INSTANCE.getContainingClient(c.getBlockPos());
        return sub == null ? p : sub.renderPose(partialTick).transformPosition(p);
    }

    private static void ribbon(VertexConsumer vc, Matrix4f m, Vec3[] points, Vec3 half, int color) {
        for (Vec3 p : points) {
            vc.addVertex(m, (float) (p.x + half.x), (float) (p.y + half.y), (float) (p.z + half.z)).setColor(color).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(m, (float) (p.x - half.x), (float) (p.y - half.y), (float) (p.z - half.z)).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        }
    }
}
