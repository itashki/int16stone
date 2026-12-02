package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.SignalNetwork;
import com.int16stone.WireEnd;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * The wires a held tool is aimed at, picked each tick and drawn with a rim by {@link WireRenderer}: the one wire the
 * Portable Signal Reader reads, with its network's table in the top-left corner, and the wires a Wire Cutter's click would cut.
 */
public final class ReaderHud {
    private static final int COLS = 4;
    private static final int CELL_W = 52;
    private static final int ROW_H = 11;
    private static final int X0 = 6;
    private static final int Y0 = 6;
    // each wire as the renderer meets it: its lower-UUID end and the far end's id
    private static Set<WireEnd.Hit> aimed = Set.of();
    // the aimed wire's network, while the reader is held
    private static int[] reading;

    private ReaderHud() {}

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        aimed = Set.of();
        reading = null;
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        // the reader reads from either hand; the cutter's click is certain only from the main hand
        boolean reader = mc.player.getMainHandItem().is(Int16stone.PORTABLE_READER.get())
                || mc.player.getOffhandItem().is(Int16stone.PORTABLE_READER.get());
        boolean cutter = mc.player.getMainHandItem().is(Int16stone.WIRE_CUTTER.get());
        if (!reader && !cutter) return;
        WireEnd.Hit hit = WireEnd.pick(mc.player);
        if (reader && hit != null) reading = hit.end().wireSignals();
        // the cutter's click goes to the block under the crosshair first: on a connector or a plate it cuts every wire of
        // the end it means, whatever hangs in front
        WireEnd end = cutter && mc.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK
                ? WireEnd.aimed(mc.level, block.getBlockPos(), block.getLocation()) : null;
        if (end != null) aimed = wires(mc.level, end);
        else if (hit != null) aimed = Set.of(hit);
    }

    private static Set<WireEnd.Hit> wires(Level level, WireEnd end) {
        Set<WireEnd.Hit> out = new HashSet<>();
        for (UUID other : end.links().keySet()) {
            WireEnd far = WireEnd.find(level, other);
            if (far != null) out.add(end.uuid().compareTo(other) < 0 ? new WireEnd.Hit(end, other) : new WireEnd.Hit(far, end.uuid()));
        }
        return out;
    }

    /** Whether the wire from {@code from}, its lower-UUID end, to the end {@code other} is aimed at. */
    static boolean aims(WireEnd from, UUID other) {
        return !aimed.isEmpty() && aimed.contains(new WireEnd.Hit(from, other));
    }

    public static void onRender(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) return;
        int[] signals = reading;
        if (signals == null) return;

        GuiGraphics g = event.getGuiGraphics();
        for (int k = 0; k < SignalNetwork.CHANNELS; k++) {
            int x = X0 + (k % COLS) * CELL_W;
            int y = Y0 + (k / COLS) * ROW_H;
            g.fill(x, y + 1, x + 7, y + 8, 0xFF000000 | DyeColor.byId(k).getTextColor());
            boolean none = signals[k] == SignalNetwork.NONE;
            String text = none ? "none" : String.valueOf(signals[k]);
            g.drawString(mc.font, text, x + 10, y, none ? 0xFF777777 : 0xFFFFFFFF, true);
        }
    }
}
