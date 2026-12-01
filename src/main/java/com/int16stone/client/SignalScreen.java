package com.int16stone.client;

import com.int16stone.SignalMenu;
import com.int16stone.SignalNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

public class SignalScreen extends AbstractContainerScreen<SignalMenu> {
    private EditBox box;

    public SignalScreen(SignalMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageHeight = 60;
    }

    @Override
    protected void init() {
        super.init();
        box = new EditBox(font, leftPos + 8, topPos + 36, 60, 16, title);
        box.setFilter(s -> s.matches("-?\\d{0,5}"));
        box.setResponder(s -> {
            if (s.isEmpty() || s.equals("-")) return;
            int value = Mth.clamp(Integer.parseInt(s), SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, value);
        });
        addRenderableWidget(box);
        setInitialFocus(box);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256) return super.keyPressed(key, scan, mods);
        return box.keyPressed(key, scan, mods) || box.canConsumeInput() || super.keyPressed(key, scan, mods);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF222222);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        g.drawString(font, Component.translatable("message.int16stone.signal", menu.signal()), 8, 22, 0xFFFFFF, false);
    }
}
