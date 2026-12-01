package com.int16stone.client;

import com.int16stone.WireEnd;
import com.int16stone.PortableReaderItem;
import com.int16stone.SignalNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Portable reader: while it is held and a wire is aimed at, draws that wire highlighted and its network's table in the top-left corner. */
public final class ReaderHud {
    private static final int COLS = 4;
    private static final int CELL_W = 52;
    private static final int ROW_H = 11;
    private static final int X0 = 6;
    private static final int Y0 = 6;
    private static WireEnd.Hit target;
    private static int[] reading;

    private ReaderHud() {}

    private static boolean holding(Player p) {
        return p.getMainHandItem().getItem() instanceof PortableReaderItem || p.getOffhandItem().getItem() instanceof PortableReaderItem;
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        target = null;
        if (mc.player == null || mc.level == null || mc.screen != null || !holding(mc.player)) return;
        target = WireEnd.pick(mc.player);
        if (target != null) reading = target.end().wireSignals();
    }

    /** A thick ribbon in the wire's colour over the aimed wire, in world space as the pick measures it. */
    public static void highlight(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (target == null || mc.level == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        WireEnd far = WireEnd.find(mc.level, target.other());
        if (far == null || target.end().host.entity().isRemoved()) return;
        Vec3 from = target.end().point();
        Integer channel = target.end().links().get(target.other());
        if (channel == null) return;
        Vec3 d = far.point().subtract(from);
        WireRenderer.glow(event, from, d, new Vec3(0, -1, 0), channel);
    }

    public static void onRender(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) return;
        if (target == null) return;
        int[] signals = reading;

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
