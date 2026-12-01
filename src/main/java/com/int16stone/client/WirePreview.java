package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.WireCoilItem;
import com.int16stone.WireEnd;
import dev.ryanhcode.sable.companion.SableCompanion;
import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The wire a held coil would place: from the pending first end to the aimed one, red when it cannot be placed. */
final class WirePreview {
    private WirePreview() {}

    static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = mc.player.getItemInHand(hand);
            GlobalPos start = stack.get(Int16stone.LINK_START.get());
            if (!(stack.getItem() instanceof WireCoilItem coil) || start == null || !start.dimension().equals(mc.level.dimension())) continue;
            WireEnd a = WireEnd.at(mc.level, new WireEnd.Node(start.pos(), stack.getOrDefault(Int16stone.LINK_PORT.get(), 0)));
            // both ends in world space: a sub-level's blocks live far away in its plot
            Vec3 from = a != null ? a.point() : SableCompanion.INSTANCE.projectOutOfSubLevel(mc.level, Vec3.atCenterOf(start.pos()));
            Vec3 to;
            boolean ok = false;
            if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                // the end the click would pick: on a plate, the post nearest to the crosshair
                WireEnd b = WireEnd.aimed(mc.level, hit.getBlockPos(), hit.getLocation());
                to = b != null ? b.point() : SableCompanion.INSTANCE.projectOutOfSubLevel(mc.level, hit.getLocation());
                ok = a != null && b != null && a != b && !coil.tooFar(a, b) && !WireCoilItem.blocked(mc.level, a, b);
            } else {
                to = mc.player.getEyePosition().add(mc.player.getViewVector(1).scale(3));
            }
            WireRenderer.glow(event, from, to.subtract(from), Vec3.ZERO, ok ? coil.channel() : -1);
            return;
        }
    }
}
