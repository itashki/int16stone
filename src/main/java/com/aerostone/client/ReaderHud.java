package com.aerostone.client;

import com.aerostone.ConnectorBlockEntity;
import com.aerostone.PortableReaderItem;
import com.aerostone.SignalNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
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
    static final int HIGHLIGHT = -2;
    private static ConnectorBlockEntity.Hit target;
    private static int[] reading;

    private ReaderHud() {}

    private static boolean holding(Player p) {
        return p.getMainHandItem().getItem() instanceof PortableReaderItem || p.getOffhandItem().getItem() instanceof PortableReaderItem;
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        target = null;
        if (mc.player == null || mc.level == null || mc.screen != null || !holding(mc.player)) return;
        target = ConnectorBlockEntity.pick(mc.player);
        if (target != null) reading = target.end().networkSignals();
    }

    /** A thick white ribbon over the aimed wire, in world space as the pick measures it. */
    public static void highlight(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (target == null || mc.level == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        ConnectorBlockEntity far = ConnectorBlockEntity.find(mc.level, target.other());
        if (far == null || target.end().isRemoved()) return;
        Vec3 from = ConnectorBlockEntity.world(mc.level, target.end().getBlockPos());
        Vec3 d = ConnectorBlockEntity.world(mc.level, far.getBlockPos()).subtract(from);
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
        Vec3 down = new Vec3(0, -1, 0);
        float half = 0.08f;
        ConnectorRenderer.ribbon(vc, m, (float) d.x, (float) d.y, (float) d.z, len, 0, half, 0, down, LightTexture.FULL_BRIGHT, HIGHLIGHT);
        ConnectorRenderer.ribbon(vc, m, (float) d.x, (float) d.y, (float) d.z, len, px * half, 0, pz * half, down, LightTexture.FULL_BRIGHT, HIGHLIGHT);
        buffers.endBatch(RenderType.leash());
        pose.popPose();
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
