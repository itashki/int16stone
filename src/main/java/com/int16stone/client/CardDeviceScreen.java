package com.int16stone.client;

import com.int16stone.CardDeviceMenu;
import com.int16stone.PunchCard;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The Punch Card Reader's or Writer's screen: the card slot, the controls, what it is doing, and the player's inventory. */
public class CardDeviceScreen extends AbstractContainerScreen<CardDeviceMenu> {
    private EditBox period; // the reader's
    private Button loop;
    private boolean loading; // setValue always fires the responder; a fill must not send

    public CardDeviceScreen(CardDeviceMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = CardDeviceMenu.INV_Y + 82;
        inventoryLabelY = CardDeviceMenu.INV_Y - 11;
    }

    private void click(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.int16stone.card." + key, args);
    }

    @Override
    protected void init() {
        super.init();
        int[] ids = menu.reader ? new int[] {CardDeviceMenu.START, CardDeviceMenu.STOP, CardDeviceMenu.PAUSE, CardDeviceMenu.RESUME}
                : new int[] {CardDeviceMenu.START, CardDeviceMenu.PAUSE, CardDeviceMenu.RESUME};
        String[] keys = {"start", "stop", "pause", "resume"};
        int w = (imageWidth - 16 - (ids.length - 1) * 4) / ids.length;
        for (int i = 0; i < ids.length; i++) {
            int id = ids[i];
            addRenderableWidget(Button.builder(text("button." + keys[id]), b -> click(id))
                    .bounds(leftPos + 8 + i * (w + 4), topPos + 42, w, 20).build());
        }
        if (!menu.reader) return;
        period = new EditBox(font, leftPos + 60, topPos + 70, 44, 16, text("period"));
        period.setFilter(s -> s.matches("\\d{0,5}"));
        period.setResponder(s -> {
            if (loading || s.isEmpty()) return;
            int p = Math.min(Integer.parseInt(s), PunchCard.MAX_PERIOD);
            if (p >= 1) click(CardDeviceMenu.PERIOD_BASE + p);
        });
        addRenderableWidget(period);
        loop = addRenderableWidget(Button.builder(Component.empty(), b -> click(CardDeviceMenu.LOOP_BUTTON))
                .bounds(leftPos + 112, topPos + 68, 56, 20).build());
    }

    @Override
    protected void containerTick() {
        if (!menu.reader) return;
        if (!period.isFocused()) {
            String v = String.valueOf(menu.period());
            if (!period.getValue().equals(v)) {
                loading = true;
                period.setValue(v);
                loading = false;
            }
        }
        loop.setMessage(text(menu.loop() ? "loop.on" : "loop.off"));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 || period == null) return super.keyPressed(key, scan, mods);
        return period.keyPressed(key, scan, mods) || period.canConsumeInput() || super.keyPressed(key, scan, mods);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF222222);
        slot(g, leftPos + CardDeviceMenu.SLOT_X, topPos + CardDeviceMenu.SLOT_Y);
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) slot(g, leftPos + 8 + c * 18, topPos + CardDeviceMenu.INV_Y + r * 18);
        for (int c = 0; c < 9; c++) slot(g, leftPos + 8 + c * 18, topPos + CardDeviceMenu.INV_Y + 58);
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF000000);
        g.fill(x, y, x + 16, y + 16, 0xFF555555);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xAAAAAA, false);
        Component status;
        if (!menu.getSlot(0).hasItem()) status = text("insert");
        else {
            String kind = menu.reader ? "reader" : "writer";
            int shown = menu.reader ? Math.min(menu.pos() + 1, menu.size()) : menu.size();
            status = text(kind + ".status." + menu.status(), shown, menu.reader ? menu.size() : menu.max());
        }
        g.drawWordWrap(font, status, 8, 20, CardDeviceMenu.SLOT_X - 12, 0xFFFFFF);
        if (menu.reader) g.drawString(font, text("period"), 8, 74, 0xFFFFFF, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
