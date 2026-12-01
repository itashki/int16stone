package com.int16stone;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Right-click two connectors (or plates' posts) in turn to wire them together. Each coloured coil is its own item;
 * a multi coil carries every channel, and a big coil too but over a longer reach.
 */
public class WireCoilItem extends Item {
    public static final int MAX_LENGTH = 12;
    // a wire snaps beyond this; the slack over MAX_LENGTH keeps a full-length wire from snapping on physics jitter
    public static final int SNAP_LENGTH = 15;
    // big wires: 384 is the build height, so 400 leaves headroom for the >= check; same slack idea as above
    public static final int BIG_MAX_LENGTH = 400;
    public static final int BIG_SNAP_LENGTH = 420;

    // undyed wires are black
    public static final DyeColor DEFAULT_COLOR = DyeColor.BLACK;

    private final DyeColor color; // null for multi and big
    private final boolean big;

    /** A null colour makes a multi coil; a big coil is also multi: it carries every channel and takes no dye. */
    public WireCoilItem(DyeColor color, boolean big, Properties properties) {
        super(properties);
        this.color = color;
        this.big = big;
    }

    /** How far below its straight line a wire of length {@code len} hangs at {@code t} (0-1); the renderer and the wire pick share it. */
    public static double sag(double t, double len, int channel) {
        if (channel == SignalNetwork.BIG) return 0; // big wires run straight
        return 4 * t * (1 - t) * Math.min(0.03 * len, 1); // capped so a long big-coil wire does not droop absurdly
    }

    /**
     * A wire's colour as it is drawn: the dye's colour pulled toward grey and into a narrower range,
     * so sixteen wires on one wall read as cables, not as paint. Pure.
     */
    public static int muted(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        double grey = 0.299 * r + 0.587 * g + 0.114 * b;
        return tone(r, grey) << 16 | tone(g, grey) << 8 | tone(b, grey);
    }

    private static int tone(int c, double grey) {
        return (int) Math.round(20 + (c + (grey - c) * 0.3) * 0.72);
    }

    public static DyeColor color(ItemStack stack) {
        return stack.getItem() instanceof WireCoilItem coil && coil.color != null ? coil.color : DEFAULT_COLOR;
    }

    public static ItemStack coil(int channel) {
        if (channel == SignalNetwork.BIG) return new ItemStack(Int16stone.BIG_WIRE_COIL.get());
        if (channel == SignalNetwork.MULTI) return new ItemStack(Int16stone.MULTI_WIRE_COIL.get());
        return new ItemStack(Int16stone.WIRE_COILS.get(channel).get());
    }

    @Override
    public Component getName(ItemStack stack) {
        if (color == null) return super.getName(stack);
        return Component.translatable("item.int16stone.wire_coil.colored",
                Component.translatable("color.minecraft." + color(stack).getName()));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        // on a plate the click picks the nearest post
        WireEnd b = WireEnd.aimed(level, pos, ctx.getClickLocation());
        if (b == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        // The second click always ends a pending wire, whatever the outcome.
        GlobalPos start = stack.remove(Int16stone.LINK_START.get());
        Integer startPort = stack.remove(Int16stone.LINK_PORT.get());
        WireEnd a = start == null || !start.dimension().equals(level.dimension()) ? null
                : WireEnd.at(level, new WireEnd.Node(start.pos(), startPort == null ? 0 : startPort));
        if (big && !b.big()) {
            say(player, "need_big");
        } else if (start == null) {
            stack.set(Int16stone.LINK_START.get(), GlobalPos.of(level.dimension(), pos));
            if (b.port != 0) stack.set(Int16stone.LINK_PORT.get(), b.port);
            say(player, "start");
            reel(level, pos);
        } else if (a == b) {
            say(player, "cancelled");
        } else if (a == null) {
            say(player, "invalid");
        } else if (tooFar(a, b)) {
            say(player, big ? "too_far_big" : "too_far");
        } else if (blocked(level, a, b)) {
            say(player, "blocked");
        } else if (big && !a.big() || a.links().containsKey(b.uuid())) {
            say(player, "invalid");
        } else {
            int channel = channel();
            a.link(b.uuid(), channel);
            b.link(a.uuid(), channel);
            if (channel == SignalNetwork.BIG) a.holdReel(b.uuid());
            stack.consume(1, player);
            say(player, "connected");
            reel(level, pos);
        }
        return InteractionResult.CONSUME;
    }

    private static void reel(Level level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.BLOCKS, 1, 1);
    }

    // switching away from the coil cancels a pending wire
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && !selected && stack.has(Int16stone.LINK_START.get())
                && !(entity instanceof Player p && p.getOffhandItem() == stack)) {
            stack.remove(Int16stone.LINK_START.get());
            stack.remove(Int16stone.LINK_PORT.get());
        }
    }

    public int channel() {
        return big ? SignalNetwork.BIG : color == null ? SignalNetwork.MULTI : color.getId();
    }

    public boolean tooFar(WireEnd a, WireEnd b) {
        // Either end may sit on a Sable sub-level, whose blocks live far away in its plot; measure in world space (Companion's own distance call ignores dy and dz without Sable).
        return a.point().distanceToSqr(b.point()) >= (big ? BIG_MAX_LENGTH * BIG_MAX_LENGTH : MAX_LENGTH * MAX_LENGTH);
    }

    // Checks only the world (when an end is not on a sub-level) and the sub-levels of the two ends; other sub-levels are ignored. The sag is ignored.
    public static boolean blocked(Level level, WireEnd a, WireEnd b) {
        Vec3 wa = a.point();
        Vec3 wb = b.point();
        if (wa.distanceToSqr(wb) > 40 * 40) return false;
        SubLevelAccess sa = SableCompanion.INSTANCE.getContaining(level, a.pos());
        SubLevelAccess sb = SableCompanion.INSTANCE.getContaining(level, b.pos());
        return blockedIn(level, sa, wa, wb, a.pos(), b.pos()) || sb != sa && blockedIn(level, sb, wa, wb, a.pos(), b.pos());
    }

    /**
     * The world line from wa to wb tested in the blocks of one container: a sub-level's plot, or the world when null.
     * A block is in the way only when the line meets its collision shape, so a wire passes over a plate or beside a post.
     */
    private static boolean blockedIn(Level level, SubLevelAccess sub, Vec3 wa, Vec3 wb, BlockPos a, BlockPos b) {
        Vec3 from = sub == null ? wa : sub.logicalPose().transformPositionInverse(wa);
        Vec3 to = sub == null ? wb : sub.logicalPose().transformPositionInverse(wb);
        return BlockGetter.traverseBlocks(from, to, null,
                (c, p) -> !p.equals(a) && !p.equals(b) && level.getBlockState(p).getCollisionShape(level, p).clip(from, to, p) != null ? Boolean.TRUE : null, c -> false);
    }

    private static void say(Player player, String key) {
        if (player != null) player.displayClientMessage(Component.translatable("message.int16stone.wire." + key), true);
    }
}
