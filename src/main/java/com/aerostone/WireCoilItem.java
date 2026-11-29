package com.aerostone;

import dev.ryanhcode.sable.companion.SableCompanion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Right-click two connectors in turn to wire them together. A coil carries its dye colour (black when undyed);
 * a multi coil carries every channel, and a big coil too but over a longer reach.
 */
public class WireCoilItem extends Item {
    public static final int MAX_LENGTH = 16;
    // a wire snaps beyond this; the slack over MAX_LENGTH keeps a full-length wire from snapping on physics jitter
    public static final int SNAP_LENGTH = 20;
    // big wires: 384 is the build height, so 400 leaves headroom for the >= check; same slack idea as above
    public static final int BIG_MAX_LENGTH = 400;
    public static final int BIG_SNAP_LENGTH = 420;

    // undyed wires are black
    public static final DyeColor DEFAULT_COLOR = DyeColor.BLACK;

    private final boolean multi;
    private final boolean big;

    /** A big coil is also multi: it carries every channel and takes no dye. */
    public WireCoilItem(boolean multi, boolean big, Properties properties) {
        // a default component, so black coils stack whether dyed, crafted or dropped
        super(multi ? properties : properties.component(DataComponents.BASE_COLOR, DEFAULT_COLOR));
        this.multi = multi;
        this.big = big;
    }

    /** How far below its straight line a wire of length {@code len} hangs at {@code t} (0-1); the renderer and the wire pick share it. */
    public static double sag(double t, double len) {
        return 4 * t * (1 - t) * 0.05 * len;
    }

    public static DyeColor color(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BASE_COLOR, DEFAULT_COLOR);
    }

    public static ItemStack coil(int channel) {
        if (channel == SignalNetwork.BIG) return new ItemStack(Aerostone.BIG_WIRE_COIL.get());
        if (channel == SignalNetwork.MULTI) return new ItemStack(Aerostone.MULTI_WIRE_COIL.get());
        ItemStack stack = new ItemStack(Aerostone.WIRE_COIL.get());
        stack.set(DataComponents.BASE_COLOR, DyeColor.byId(channel));
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (multi) return super.getName(stack);
        return Component.translatable(getDescriptionId() + ".colored",
                Component.translatable("color.minecraft." + color(stack).getName()));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        if (!(level.getBlockState(pos).getBlock() instanceof ConnectorBlock block)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        // The second click always ends a pending wire, whatever the outcome.
        GlobalPos start = stack.remove(Aerostone.LINK_START.get());
        if (big && !block.big) {
            say(player, "need_big");
        } else if (start == null) {
            stack.set(Aerostone.LINK_START.get(), GlobalPos.of(level.dimension(), pos));
            say(player, "start");
        } else if (!start.dimension().equals(level.dimension())) {
            say(player, "invalid");
        } else if (start.pos().equals(pos)) {
            say(player, "cancelled");
        // Either end may sit on a Sable sub-level, whose blocks live far away in its plot; Companion measures in world space.
        } else if (SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, Vec3.atCenterOf(start.pos()), Vec3.atCenterOf(pos)) >= (big ? BIG_MAX_LENGTH * BIG_MAX_LENGTH : MAX_LENGTH * MAX_LENGTH)) {
            say(player, big ? "too_far_big" : "too_far");
        } else if (!(level.getBlockEntity(start.pos()) instanceof ConnectorBlockEntity a)
                || !(level.getBlockEntity(pos) instanceof ConnectorBlockEntity b)
                || big && !a.big()
                || a.links().containsKey(b.uuid())) {
            say(player, "invalid");
        } else {
            int channel = big ? SignalNetwork.BIG : multi ? SignalNetwork.MULTI : color(stack).getId();
            a.link(b.uuid(), channel);
            b.link(a.uuid(), channel);
            stack.consume(1, player);
            say(player, "connected");
        }
        return InteractionResult.CONSUME;
    }

    private static void say(Player player, String key) {
        if (player != null) player.displayClientMessage(Component.translatable("message.aerostone.wire." + key), true);
    }
}
