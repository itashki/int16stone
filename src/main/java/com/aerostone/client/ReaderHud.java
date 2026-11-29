package com.aerostone.client;

import com.aerostone.PortableReaderItem;
import com.aerostone.SignalNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Draws the portable reader's table in the top-left corner while the reader is held on a wire. */
public final class ReaderHud {
    private static final int COLS = 4;
    private static final int CELL_W = 52;
    private static final int ROW_H = 11;
    private static final int X0 = 6;
    private static final int Y0 = 6;
    /** A reading older than this many ticks means the reader no longer points at a wire. */
    private static final int STALE_TICKS = 2;

    private ReaderHud() {}

    public static void onRender(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) return;
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof PortableReaderItem)) return;
        int[] signals = PortableReaderItem.reading;
        if (signals == null || mc.level.getGameTime() - PortableReaderItem.readingTick > STALE_TICKS) return;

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
