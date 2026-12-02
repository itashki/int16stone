package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.SignalNetwork;
import com.int16stone.WireCoilItem;
import com.int16stone.WireEnd;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws the hanging wires of a block entity's ends; shared by the connector and the plates. */
final class WireRenderer {
    private static final int SEGMENTS = 16;
    // a big wire runs straight for up to 400 blocks: a ring every few blocks is enough for the light to follow it
    private static final int BIG_SEGMENT_LENGTH = 4, BIG_MAX_SEGMENTS = 64;

    /**
     * How a kind of wire is drawn: a square tube {@code texels} pixels thick whose four sides share one texture,
     * {@code 4 * texels} pixels wide and {@code rows} high, which repeats along the wire. The texture's stripes run
     * diagonally and meet across its left and right edges, so they wind round the tube like twisted strands.
     */
    private record Look(ResourceLocation texture, int texels, int rows) {
        static Look of(String name, int texels, int rows) {
            return new Look(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "textures/entity/" + name + ".png"), texels, rows);
        }

        float half() {
            return texels / 32f;
        }
    }

    // sizes as art/Textures.java draws them
    private static final Look PLAIN = Look.of("wire", 1, 4), MULTI = Look.of("multi_wire", 2, 16), BIG = Look.of("big_wire", 3, 24);

    // The rim's render type: flat and full-bright like the leash it borrows its shader from, but culled, so a tube drawn
    // inside out shows only its far sides, which is the part that sticks out past the wire.
    private static final RenderType RIM = RenderType.create("int16stone_wire_rim", DefaultVertexFormat.POSITION_COLOR_LIGHTMAP,
            VertexFormat.Mode.QUADS, 1536, RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_LEASH_SHADER)
                    .setTextureState(RenderStateShard.NO_TEXTURE).setCullState(RenderStateShard.CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP).createCompositeState(false));

    /** A rim round a wire: how far it sticks out, in pixels on screen as seen from {@code eye} (in the block's frame), and its colour. */
    private record Rim(Vector3f eye, float pixels, int color) {}

    private WireRenderer() {}

    /** The longest link limit among the host's wires. */
    static int snapLength(WireEnd.Host host) {
        int max = WireCoilItem.SNAP_LENGTH;
        for (WireEnd e : host.ends()) if (e.big()) max = Math.max(max, e.snapLength()); // only a big end has longer wires
        return max;
    }

    /** Covers every wire end within reach; finite because an infinite box is not proven under Sable's sub-level transform. */
    static AABB box(WireEnd.Host host) {
        return new AABB(host.entity().getBlockPos()).inflate(snapLength(host));
    }

    /** Only the lower-UUID end draws, so the camera may be a whole wire away from it. */
    static boolean inRange(WireEnd.Host host, Vec3 camera, int viewDistance) {
        return Vec3.atCenterOf(host.entity().getBlockPos()).closerThan(camera, snapLength(host) + viewDistance);
    }

    /** Sable draws sub-level block entities with the sub-level transform; only world ones go on vanilla's off-screen list. */
    static boolean offScreen(BlockEntity be) {
        return !SableCompanion.INSTANCE.isInPlotGrid(be);
    }

    /**
     * Draws each wire of the host's ends once, from its lower-UUID end, in the block's own frame (the PoseStack's).
     * Returns the total length of the wires whose reel sits here.
     */
    static float draw(WireEnd.Host host, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        BlockPos pos = host.entity().getBlockPos();
        Level level = host.entity().getLevel();
        ClientSubLevelAccess here = SableCompanion.INSTANCE.getContainingClient(pos);
        Vec3 down = here == null ? new Vec3(0, -1, 0) : here.renderPose(partialTick).transformNormalInverse(new Vec3(0, -1, 0));
        float wound = 0;
        // screen pixels a block at this block's distance covers; a far wire's sag is a fraction of a pixel
        Minecraft client = Minecraft.getInstance();
        double dist = Math.sqrt(client.gameRenderer.getMainCamera().getPosition().distanceToSqr(Vec3.atCenterOf(pos)));
        float scale = (float) (RenderSystem.getProjectionMatrix().m11() * client.getWindow().getHeight() / (2 * Math.max(1, dist)));
        for (WireEnd from : host.ends()) {
            Vec3 start = host.anchor(from);
            for (Map.Entry<UUID, Integer> link : from.links().entrySet()) {
                UUID id = link.getKey();
                // each wire is drawn once, from its lower-UUID end; the other end only needs it for a reel it holds
                boolean draws = from.uuid().compareTo(id) < 0;
                if (!draws && !from.holdsReel(id)) continue;
                WireEnd far = from.far(id);
                if (far == null) continue;
                // far end in this block's frame: out of its sub-level, then into ours
                Vec3 end = far.local();
                ClientSubLevelAccess farSub = SableCompanion.INSTANCE.getContainingClient(far.pos());
                if (farSub != null) end = farSub.renderPose(partialTick).transformPosition(end);
                if (here != null) end = here.renderPose(partialTick).transformPositionInverse(end);
                Vec3 d = end.subtract(from.local());
                float len = (float) d.length();
                if (from.holdsReel(id)) wound += len;
                // shortcut: a wire is drawn only while both ends are loaded on the client; fine for 16-block wires
                if (!draws) continue;
                // both ends in the world: every ring takes the light of the block it hangs in, so a wire darkens where it
                // passes through shade. With an end on a sub-level the frames differ, so the light just runs from end to end.
                boolean sample = here == null && farSub == null;
                int farLight = sample ? 0 : LevelRenderer.getLightColor(level, far.pos()); // only read when the rings are not sampled
                int channel = link.getValue();
                if (!ReaderHud.aims(from, id)) {
                    tube(buffers, pose.last(), level, pos, start, d, len, down, channel, null, sample, packedLight, farLight, here == null ? scale : 0);
                    continue;
                }
                // the wire a held tool aims at: lit up whatever light it hangs in, inside a white rim whose dark edge
                // keeps it visible against snow and clouds; the rim is as wide on screen at any distance
                int bright = LightTexture.FULL_BRIGHT;
                tube(buffers, pose.last(), level, pos, start, d, len, down, channel, null, false, bright, bright, 0);
                Minecraft mc = Minecraft.getInstance();
                Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
                if (here != null) eye = here.renderPose(partialTick).transformPositionInverse(eye);
                Vector3f e = eye.subtract(Vec3.atLowerCornerOf(pos)).toVector3f();
                float pixels = Math.max(2, mc.getWindow().getHeight() / 360f);
                tube(buffers, pose.last(), level, pos, start, d, len, down, channel, new Rim(e, pixels, 0xFFFFFFFF), false, bright, bright, 0);
                tube(buffers, pose.last(), level, pos, start, d, len, down, channel, new Rim(e, pixels * 1.5f, 0xFF000000), false, bright, bright, 0);
            }
        }
        return wound;
    }

    private static Look look(int channel) {
        return channel == SignalNetwork.BIG ? BIG : channel == SignalNetwork.MULTI ? MULTI : PLAIN;
    }

    /**
     * One wire as a textured square tube along its sagging line; the entity shader lights its top and shades its underside.
     * With a {@code rim} it is that rim instead: the same tube, wider, flat, full-bright and inside out.
     */
    private static void tube(MultiBufferSource buffers, PoseStack.Pose pose, Level level, BlockPos origin, Vec3 start, Vec3 d,
            float len, Vec3 down, int channel, Rim rim, boolean sample, int light0, int light1, float scale) {
        if (len < 1e-3f) return;
        Look look = look(channel);
        VertexConsumer vc = buffers.getBuffer(rim != null ? RIM : RenderType.entityCutoutNoCull(look.texture()));
        // a short wire hardly sags, so it needs fewer rings (a wall of wired lamps has thousands of 1-block wires)
        int segments = channel != SignalNetwork.BIG ? rim != null ? SEGMENTS : Mth.clamp((int) Math.ceil(len * 4), 2, SEGMENTS)
                // a rim is as wide as each ring's distance from the eye makes it, so beside a long wire its rings must be
                // close together; a big wire is straight, so more rings draw the same line
                : rim != null ? Math.max(1, (int) (len * 2)) : Mth.clamp((int) (len / BIG_SEGMENT_LENGTH), 1, BIG_MAX_SEGMENTS);
        // seen from afar a sagging wire needs fewer rings still: n straight pieces miss the curve by sag / n^2, and a
        // quarter of a pixel does not show ({@code scale}: pixels per block there, 0 to leave the rings alone)
        if (scale > 0 && rim == null && channel != SignalNetwork.BIG) {
            double sagPixels = WireCoilItem.sag(0.5, len, channel) * scale;
            segments = Math.min(segments, Math.max(1, (int) Math.ceil(Math.sqrt(sagPixels * 4))));
        }
        // only a plain wire is tinted; the bundles carry their strands' colours in the texture
        int color = rim != null ? rim.color() : channel < SignalNetwork.MULTI
                ? FastColor.ARGB32.opaque(WireCoilItem.muted(DyeColor.byId(channel).getTextureDiffuseColor())) : -1;
        // how much wider a rim's tube is per block of distance from the eye: a pixel is 2 / (m11 * height) of the distance
        float grow = rim == null ? 0
                : rim.pixels() * 2 / (RenderSystem.getProjectionMatrix().m11() * Minecraft.getInstance().getWindow().getHeight());
        float half = look.half(), prevHalf = half;
        Vector3f up = new Vector3f((float) -down.x, (float) -down.y, (float) -down.z);
        // the wire's centre line, one point per ring
        Vector3f[] points = new Vector3f[segments + 1];
        for (int i = 0; i <= segments; i++) points[i] = point(start, d, len, down, channel, (float) i / segments);
        Vector3f dir = new Vector3f(), side = new Vector3f(), over = new Vector3f(), prevS = new Vector3f(), prevU = new Vector3f();
        float prevV = 0;
        int prevLight = light0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        long litBlock = 0;
        int lit = -1; // the last block sampled and its light: neighbouring rings mostly hang in one block
        for (int i = 0; i <= segments; i++) {
            Vector3f c = points[i];
            // the wire's direction here, from the rings before and after
            points[Math.min(segments, i + 1)].sub(points[Math.max(0, i - 1)], dir).normalize();
            // the tube's sideways and upward axes; a wire running straight up has no "sideways", so it takes the x axis
            dir.cross(up, side);
            if (side.lengthSquared() < 1e-6f) dir.cross(new Vector3f(1, 0, 0), side);
            if (side.lengthSquared() < 1e-6f) dir.cross(new Vector3f(0, 0, 1), side);
            side.normalize();
            side.cross(dir, over).normalize();
            if (rim != null) half = look.half() + grow * c.distance(rim.eye());
            float v = i == 0 ? 0 : prevV + c.distance(points[i - 1]) * 16f / look.rows();
            int light;
            if (sample) {
                at.set(Mth.floor(origin.getX() + c.x), Mth.floor(origin.getY() + c.y), Mth.floor(origin.getZ() + c.z));
                if (lit < 0 || at.asLong() != litBlock) {
                    litBlock = at.asLong();
                    lit = LevelRenderer.getLightColor(level, at);
                }
                light = lit;
            } else {
                light = lerpLight(light0, light1, (float) i / segments);
            }
            if (i > 0) {
                Vector3f p = points[i - 1];
                // the four sides in turn round the tube: top, right, bottom, left
                for (int f = 0; f < 4; f++) {
                    float a0 = corner(f, true), b0 = corner(f, false), a1 = corner(f + 1, true), b1 = corner(f + 1, false);
                    float nx = (a0 + a1) / 2, ny = (b0 + b1) / 2; // the side's normal, in (side, over) terms
                    float u0 = f / 4f, u1 = (f + 1) / 4f;
                    if (rim != null) {
                        // the other way round, so the side faces into the tube
                        flat(vc, pose, c, side, over, a0 * half, b0 * half, color);
                        flat(vc, pose, c, side, over, a1 * half, b1 * half, color);
                        flat(vc, pose, p, prevS, prevU, a1 * prevHalf, b1 * prevHalf, color);
                        flat(vc, pose, p, prevS, prevU, a0 * prevHalf, b0 * prevHalf, color);
                        continue;
                    }
                    vertex(vc, pose, p, prevS, prevU, a0 * half, b0 * half, u0, prevV, color, prevLight, nx, ny);
                    vertex(vc, pose, p, prevS, prevU, a1 * half, b1 * half, u1, prevV, color, prevLight, nx, ny);
                    vertex(vc, pose, c, side, over, a1 * half, b1 * half, u1, v, color, light, nx, ny);
                    vertex(vc, pose, c, side, over, a0 * half, b0 * half, u0, v, color, light, nx, ny);
                }
            }
            prevS.set(side);
            prevU.set(over);
            prevHalf = half;
            prevV = v;
            prevLight = light;
        }
    }

    /** Corner {@code i} of the square cross-section, going round from the top left: its sideways ({@code x}) or upward part, -1 or 1. */
    private static float corner(int i, boolean x) {
        return switch (i & 3) {
            case 0 -> x ? -1 : 1;
            case 1 -> 1;
            case 2 -> x ? 1 : -1;
            default -> -1;
        };
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vector3f c, Vector3f side, Vector3f over, float a, float b,
            float u, float v, int color, int light, float nx, float ny) {
        vc.addVertex(pose, c.x + side.x * a + over.x * b, c.y + side.y * a + over.y * b, c.z + side.z * a + over.z * b)
                .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, side.x * nx + over.x * ny, side.y * nx + over.y * ny, side.z * nx + over.z * ny);
    }

    private static void flat(VertexConsumer vc, PoseStack.Pose pose, Vector3f c, Vector3f side, Vector3f over, float a, float b, int color) {
        vc.addVertex(pose, c.x + side.x * a + over.x * b, c.y + side.y * a + over.y * b, c.z + side.z * a + over.z * b)
                .setColor(color).setLight(LightTexture.FULL_BRIGHT);
    }

    /** The wire's centre at {@code t} (0-1), in the block's frame. */
    private static Vector3f point(Vec3 start, Vec3 d, float len, Vec3 down, int channel, float t) {
        float sag = (float) WireCoilItem.sag(t, len, channel);
        return new Vector3f((float) (start.x + d.x * t + down.x * sag), (float) (start.y + d.y * t + down.y * sag),
                (float) (start.z + d.z * t + down.z * sag));
    }

    private static int lerpLight(int a, int b, float t) {
        return LightTexture.pack((int) Mth.lerp(t, LightTexture.block(a), LightTexture.block(b)),
                (int) Mth.lerp(t, LightTexture.sky(a), LightTexture.sky(b)));
    }

    /**
     * The preview of the wire a held coil would place: two thick ribbons from {@code from} (world space) along {@code d},
     * in the wire's colour; a zero {@code down} draws them straight.
     */
    static void glow(RenderLevelStageEvent event, Vec3 from, Vec3 d, Vec3 down, int channel) {
        Minecraft mc = Minecraft.getInstance();
        float len = (float) d.length();
        float h = (float) Math.sqrt(d.x * d.x + d.z * d.z);
        float px = h < 1e-4f ? 1 : (float) (-d.z / h), pz = h < 1e-4f ? 0 : (float) (d.x / h);
        Vec3 cam = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(from.x - cam.x, from.y - cam.y, from.z - cam.z);
        var buffers = mc.renderBuffers().bufferSource();
        var vc = buffers.getBuffer(RenderType.leash());
        var m = pose.last().pose();
        float half = channel == SignalNetwork.BIG ? 0.11f : channel == SignalNetwork.MULTI ? 0.08f : 0.05f;
        int light = LightTexture.FULL_BRIGHT;
        ribbon(vc, m, (float) d.x, (float) d.y, (float) d.z, len, 0, half, 0, down, light, channel);
        // leash is a connected strip: fetch again so the second ribbon does not join the first with a stray band
        ribbon(buffers.getBuffer(RenderType.leash()), m, (float) d.x, (float) d.y, (float) d.z, len, px * half, 0, pz * half, down, light, channel);
        buffers.endBatch(RenderType.leash());
        pose.popPose();
    }

    private static void ribbon(VertexConsumer vc, Matrix4f m, float dx, float dy, float dz, float len,
            float ox, float oy, float oz, Vec3 down, int light, int channel) {
        for (int i = 0; i <= SEGMENTS; i++) {
            float t = (float) i / SEGMENTS;
            float sag = (float) WireCoilItem.sag(t, len, channel);
            float x = dx * t + (float) down.x * sag, y = dy * t + (float) down.y * sag, z = dz * t + (float) down.z * sag;
            // a highlight keeps the dye's full colour; a multi wire cycles through every colour along its length
            int color = channel < 0 ? 0xFFFF3030 // preview of a wire that cannot be placed
                    : FastColor.ARGB32.opaque(DyeColor.byId(channel >= SignalNetwork.MULTI ? i % 16 : channel).getTextureDiffuseColor());
            vc.addVertex(m, x + ox, y + oy, z + oz).setColor(color).setLight(light);
            vc.addVertex(m, x - ox, y - oy, z - oz).setColor(color).setLight(light);
        }
    }
}
