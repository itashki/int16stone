package com.int16stone.client;

import com.int16stone.ConnectorBlock;
import com.int16stone.ConnectorBlockEntity;
import com.int16stone.Int16stone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A connector's wires ({@link WireRenderer}) and, on a big connector that holds one, the reel. */
public class ConnectorRenderer implements BlockEntityRenderer<ConnectorBlockEntity> {
    static final ModelResourceLocation REEL_MODEL = ModelResourceLocation.standalone(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "block/big_wire_reel"));
    // the wound core of big_wire_reel.json is 10 px across
    private static final float REEL_RADIUS = 5 / 16f;

    public ConnectorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(ConnectorBlockEntity be) {
        return WireRenderer.offScreen(be);
    }

    @Override
    public AABB getRenderBoundingBox(ConnectorBlockEntity be) {
        return WireRenderer.box(be);
    }

    @Override
    public boolean shouldRender(ConnectorBlockEntity be, Vec3 camera) {
        return WireRenderer.inRange(be, camera, getViewDistance());
    }

    @Override
    public void render(ConnectorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        float wound = WireRenderer.draw(be, partialTick, pose, buffers, packedLight);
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
}
