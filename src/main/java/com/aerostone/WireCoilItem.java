package com.aerostone;

import dev.ryanhcode.sable.companion.SableCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Right-click two connectors in turn to wire them together. */
public class WireCoilItem extends Item {
    public static final int MAX_LENGTH = 16;
    // a wire snaps beyond this; the slack over MAX_LENGTH keeps a full-length wire from snapping on physics jitter
    public static final int SNAP_LENGTH = 20;

    public WireCoilItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        if (!(level.getBlockState(pos).getBlock() instanceof ConnectorBlock)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        // The second click always ends a pending wire, whatever the outcome.
        GlobalPos start = stack.remove(Aerostone.LINK_START.get());
        if (start == null) {
            stack.set(Aerostone.LINK_START.get(), GlobalPos.of(level.dimension(), pos));
            say(player, "start");
        } else if (!start.dimension().equals(level.dimension())) {
            say(player, "invalid");
        } else if (start.pos().equals(pos)) {
            say(player, "cancelled");
        // Either end may sit on a Sable sub-level, whose blocks live far away in its plot; Companion measures in world space.
        } else if (SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, Vec3.atCenterOf(start.pos()), Vec3.atCenterOf(pos)) >= MAX_LENGTH * MAX_LENGTH) {
            say(player, "too_far");
        } else if (!(level.getBlockEntity(start.pos()) instanceof ConnectorBlockEntity a)
                || !(level.getBlockEntity(pos) instanceof ConnectorBlockEntity b)
                || a.links().contains(b.uuid())
                // both ends must accept the wire
                || !a.accepts(b, false) || !b.accepts(a, false)) {
            say(player, "invalid");
        } else {
            a.link(b.uuid());
            b.link(a.uuid());
            stack.consume(1, player);
            say(player, "connected");
        }
        return InteractionResult.CONSUME;
    }

    private static void say(Player player, String key) {
        if (player != null) player.displayClientMessage(Component.translatable("message.aerostone.wire." + key), true);
    }
}
