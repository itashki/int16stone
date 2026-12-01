package com.int16stone.client;

import com.int16stone.ConnectorBlockEntity;
import com.int16stone.SignalNetwork;
import com.int16stone.WireCoilItem;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.SableCompanion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.int16stone.Int16stone;
import com.int16stone.ConnectorBlock;
import com.mojang.math.Axis;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class ConnectorRenderer implements BlockEntityRenderer<ConnectorBlockEntity> {
    private static final int SEGMENTS = 16;
    private static final float HALF = 0.03f;
    static final ModelResourceLocation REEL_MODEL = ModelResourceLocation.standalone(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "block/big_wire_reel"));
    // the wound core of big_wire_reel.json is 10 px across
    private static final float REEL_RADIUS = 5 / 16f;

    public ConnectorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(ConnectorBlockEntity be) {
        // Sable draws sub-level block entities with the sub-level transform; only world connectors go on vanilla's off-screen list
        return !SableCompanion.INSTANCE.isInPlotGrid(be);
    }

    @Override
    public AABB getRenderBoundingBox(ConnectorBlockEntity be) {
        // covers every wire end within reach; finite because an infinite box is not proven under Sable's sub-level transform
        return new AABB(be.getBlockPos()).inflate(be.snapLength());
    }

    @Override
    public boolean shouldRender(ConnectorBlockEntity be, Vec3 camera) {
        // only the lower-UUID end draws, so the camera may be a whole wire away from it
        return Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, be.snapLength() + getViewDistance());
    }

    @Override
    public void render(ConnectorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        BlockPos pos = be.getBlockPos();
        ClientSubLevelAccess here = SableCompanion.INSTANCE.getContainingClient(pos);
        Vec3 down = here == null ? new Vec3(0, -1, 0) : here.renderPose(partialTick).transformNormalInverse(new Vec3(0, -1, 0));
        float wound = 0;
        for (Map.Entry<UUID, Integer> link : be.links().entrySet()) {
            UUID id = link.getKey();
            ConnectorBlockEntity far = ConnectorBlockEntity.find(be.getLevel(), id);
            if (far == null) continue;
            BlockPos other = far.getBlockPos();
            // far end in this connector's frame (the PoseStack's frame): out of its sub-level, then into ours
            Vec3 end = Vec3.atCenterOf(other);
            ClientSubLevelAccess farSub = SableCompanion.INSTANCE.getContainingClient(other);
            if (farSub != null) end = farSub.renderPose(partialTick).transformPosition(end);
            if (here != null) end = here.renderPose(partialTick).transformPositionInverse(end);
            Vec3 d = end.subtract(Vec3.atCenterOf(pos));
            float dx = (float) d.x, dy = (float) d.y, dz = (float) d.z;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (be.holdsReel(id)) wound += len;
            // shortcut: a wire is drawn only while both ends are loaded on the client; fine for 16-block wires
            if (be.uuid().compareTo(id) >= 0) continue;
            float h = (float) Math.sqrt(dx * dx + dz * dz);
            // horizontal perpendicular to the wire; X axis for a vertical wire
            float px = h < 1e-4f ? 1 : -dz / h, pz = h < 1e-4f ? 0 : dx / h;
            int channel = link.getValue();
            float half = channel == SignalNetwork.BIG ? 2 * HALF : HALF;
            Matrix4f m = pose.last().pose();
            ribbon(buffers.getBuffer(RenderType.leash()), m, dx, dy, dz, len, 0, half, 0, down, packedLight, channel);
            ribbon(buffers.getBuffer(RenderType.leash()), m, dx, dy, dz, len, px * half, 0, pz * half, down, packedLight, channel);
        }
        if (wound > 0 || pendingReel(be)) drawReel(be, wound / REEL_RADIUS, pose, buffers, packedLight, packedOverlay);
    }

    /** The local player holds a big coil whose first click was this connector. */
    private static boolean pendingReel(ConnectorBlockEntity be) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            var start = stack.get(Int16stone.LINK_START.get());
            if (stack.is(Int16stone.BIG_WIRE_COIL.get()) && start != null
                    && start.dimension().equals(be.getLevel().dimension()) && start.pos().equals(be.getBlockPos())) return true;
        }
        return false;
    }

    /** The reel model, turned like big_wire_connector.json turns the stand, then spun about its X axle. */
    private static void drawReel(ConnectorBlockEntity be, float angle, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        Direction face = be.getBlockState().getValue(ConnectorBlock.FACING);
        int x = switch (face) { case UP -> 0; case DOWN -> 180; default -> 90; };
        int y = switch (face) { case EAST -> 90; case SOUTH -> 180; case WEST -> 270; default -> 0; };
        var mc = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-y));
        pose.mulPose(Axis.XP.rotationDegrees(-x));
        pose.mulPose(Axis.XP.rotation(angle));
        pose.translate(-0.5, -0.5, -0.5);
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()),
                be.getBlockState(), mc.getModelManager().getModel(REEL_MODEL), 1, 1, 1, light, overlay);
        pose.popPose();
    }

    /** A thick two-ribbon highlight from {@code from} (a block centre) along {@code d}, in the wire's colour; a zero {@code down} draws it straight. */
    static void glow(RenderLevelStageEvent event, Vec3 from, Vec3 d, Vec3 down, int channel) {
        Minecraft mc = Minecraft.getInstance();
        float len = (float) d.length();
        float h = (float) Math.sqrt(d.x * d.x + d.z * d.z);
        float px = h < 1e-4f ? 1 : (float) (-d.z / h), pz = h < 1e-4f ? 0 : (float) (d.x / h);
        Vec3 cam = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        pose.pushPose();
        // the ribbon adds 0.5 itself, so start from the block corner
        pose.translate(from.x - 0.5 - cam.x, from.y - 0.5 - cam.y, from.z - 0.5 - cam.z);
        var buffers = mc.renderBuffers().bufferSource();
        var vc = buffers.getBuffer(RenderType.leash());
        var m = pose.last().pose();
        float half = channel == SignalNetwork.BIG ? 0.07f : 0.045f;
        int light = LightTexture.FULL_BRIGHT;
        ribbon(vc, m, (float) d.x, (float) d.y, (float) d.z, len, 0, half, 0, down, light, channel);
        // leash is a connected strip: fetch again so the second ribbon does not join the first with a stray band
        ribbon(buffers.getBuffer(RenderType.leash()), m, (float) d.x, (float) d.y, (float) d.z, len, px * half, 0, pz * half, down, light, channel);
        buffers.endBatch(RenderType.leash());
        pose.popPose();
    }

    static void ribbon(VertexConsumer vc, Matrix4f m, float dx, float dy, float dz, float len,
            float ox, float oy, float oz, Vec3 down, int light, int channel) {
        for (int i = 0; i <= SEGMENTS; i++) {
            float t = (float) i / SEGMENTS;
            float sag = (float) WireCoilItem.sag(t, len, channel);
            float x = 0.5f + dx * t + (float) down.x * sag, y = 0.5f + dy * t + (float) down.y * sag,
                    z = 0.5f + dz * t + (float) down.z * sag;
            // a multi wire cycles through every colour along its length
            int color = channel < 0 ? 0xFFFF3030 // preview of a wire that cannot be placed
                    : FastColor.ARGB32.opaque(DyeColor.byId(channel >= SignalNetwork.MULTI ? i % 16 : channel).getTextureDiffuseColor());
            vc.addVertex(m, x + ox, y + oy, z + oz).setColor(color).setLight(light);
            vc.addVertex(m, x - ox, y - oy, z - oz).setColor(color).setLight(light);
        }
    }
}
