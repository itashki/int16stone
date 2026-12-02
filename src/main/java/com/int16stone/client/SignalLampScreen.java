package com.int16stone.client;

import com.int16stone.SignalLamp;
import com.int16stone.SignalLampMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;

/** Per pin: its name, a channel button and the setting it reads without a signal; under them, the colour and light it gives now. */
public class SignalLampScreen extends AbstractContainerScreen<SignalLampMenu> {
    private static final int ROW = 22, TOP = 18;
    private final Button[] buttons = new Button[SignalLamp.PINS];
    private final EditBox[] boxes = new EditBox[SignalLamp.PINS];
    private boolean loading; // setValue always fires the responder; a fill must not send

    public SignalLampScreen(SignalLampMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 190;
        imageHeight = TOP + SignalLamp.PINS * ROW + 28;
    }

    static Component pinName(int pin) {
        return Component.translatable("gui.int16stone.lamp." + SignalLamp.NAMES[pin]);
    }

    private void click(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void init() {
        super.init();
        for (int p = 0; p < SignalLamp.PINS; p++) {
            int pin = p;
            int y = topPos + TOP + p * ROW;
            buttons[p] = addRenderableWidget(Button.builder(Component.empty(),
                    b -> click(pin * 17 + (menu.channel(pin) + 2) % 17)) // -1 -> 0 -> ... -> 15 -> -1
                    .bounds(leftPos + 62, y, 84, 20).build());
            EditBox box = new EditBox(font, leftPos + 150, y + 2, 32, 16, pinName(p));
            box.setFilter(s -> s.matches("\\d{0,3}"));
            box.setResponder(s -> {
                if (loading || s.isEmpty()) return;
                click(SignalLampMenu.settingButton(pin, SignalLamp.clamp(pin, Integer.parseInt(s))));
            });
            boxes[p] = addRenderableWidget(box);
        }
    }

    @Override
    protected void containerTick() {
        // data slots arrive after init, so the boxes follow them whenever they are not being typed in
        for (int p = 0; p < SignalLamp.PINS; p++) {
            if (!boxes[p].isFocused()) {
                loading = true;
                boxes[p].setValue(Integer.toString(menu.setting(p)));
                loading = false;
            }
            int ch = menu.channel(p);
            buttons[p].setMessage(ch < 0 ? Component.translatable("gui.int16stone.gate.all")
                    : Component.translatable("color.minecraft." + DyeColor.byId(ch).getName()).withColor(DyeColor.byId(ch).getTextColor()));
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256) return super.keyPressed(key, scan, mods);
        return getFocused() instanceof EditBox b && (b.keyPressed(key, scan, mods) || b.canConsumeInput()) || super.keyPressed(key, scan, mods);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF222222);
        int y = topPos + TOP + SignalLamp.PINS * ROW + 4;
        int rgb = menu.value(SignalLamp.RED) << 16 | menu.value(SignalLamp.GREEN) << 8 | menu.value(SignalLamp.BLUE);
        g.fill(leftPos + 7, y - 1, leftPos + 41, y + 15, 0xFF000000);
        g.fill(leftPos + 8, y, leftPos + 40, y + 14, 0xFF000000 | rgb);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        for (int p = 0; p < SignalLamp.PINS; p++) g.drawString(font, pinName(p), 8, TOP + p * ROW + 6, 0xFFFFFF, false);
        int y = TOP + SignalLamp.PINS * ROW + 7;
        g.drawString(font, Component.translatable("gui.int16stone.lamp.now", menu.value(SignalLamp.RED),
                menu.value(SignalLamp.GREEN), menu.value(SignalLamp.BLUE), menu.value(SignalLamp.INTENSITY)), 48, y, 0xFFFFFF, false);
    }
}
