package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.ConnectorBlock;
import com.int16stone.ConnectorBlockEntity;
import com.int16stone.WireCoilItem;
import dev.ryanhcode.sable.companion.SableCompanion;
import net.minecraft.client.Minecraft;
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
            GlobalPos start = stack.get(Int16stone.LINK_START.get());
            if (!(stack.getItem() instanceof WireCoilItem coil) || start == null || !start.dimension().equals(mc.level.dimension())) continue;
            // both ends in world space: a sub-level's blocks live far away in its plot
            Vec3 from = ConnectorBlockEntity.world(mc.level, start.pos());
            Vec3 to;
            boolean ok = false;
            if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos p = hit.getBlockPos();
                boolean connector = mc.level.getBlockState(p).getBlock() instanceof ConnectorBlock;
                to = connector ? ConnectorBlockEntity.world(mc.level, p)
                        : SableCompanion.INSTANCE.projectOutOfSubLevel(mc.level, hit.getLocation());
                ok = connector && !p.equals(start.pos()) && !coil.tooFar(mc.level, start.pos(), p)
                        && !WireCoilItem.blocked(mc.level, start.pos(), p);
            } else {
                to = mc.player.getEyePosition().add(mc.player.getViewVector(1).scale(3));
            }
            ConnectorRenderer.glow(event, from, to.subtract(from), Vec3.ZERO, ok ? coil.channel() : -1);
            return;
        }
    }
}
