package com.int16stone.client;

import com.int16stone.GateOp;
import com.int16stone.SignalGateMenu;
import com.int16stone.SignalNetwork;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;

public class SignalGateScreen extends AbstractContainerScreen<SignalGateMenu> {
    private final Button[] buttons = new Button[3];
    private final EditBox[] boxes = new EditBox[5];
    private boolean loading; // setValue always fires the responder; a fill must not send

    public SignalGateScreen(SignalGateMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = menu.op == GateOp.TIMER ? 200 : 176; // room for the timer's "Signal strength" label
        imageHeight = 28 + (menu.op.inputs() + 1) * 22 + (menu.op == GateOp.TIMER ? 66 : menu.op == GateOp.RANDOM ? 44 : 0);
    }

    private static Component portName(String key) {
        return Component.translatable("gui.int16stone.gate.port." + key.toLowerCase(Locale.ROOT));
    }

    /** The first editable menu field (0 timer, 3 random, -1 none) and how many follow. */
    private int first() {
        return menu.op == GateOp.TIMER ? 0 : menu.op == GateOp.RANDOM ? 3 : -1;
    }

    private int count() {
        return menu.op == GateOp.TIMER ? 3 : 2;
    }

    private int click(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        return id;
    }

    @Override
    protected void init() {
        super.init();
        int ports = menu.op.inputs() + 1;
        for (int p = 0; p < ports; p++) {
            int port = p;
            buttons[p] = addRenderableWidget(Button.builder(Component.empty(),
                    b -> click(port * 17 + (menu.slot(port) + 2) % 17)) // -1 -> 0 -> ... -> 15 -> -1
                    .bounds(leftPos + 8, topPos + 20 + p * 22, imageWidth - 16, 20).build());
        }
        if (first() < 0) return;
        for (int f = first(); f < first() + count(); f++) {
            int field = f;
            EditBox box = new EditBox(font, leftPos + 110, topPos + 28 + ports * 22 + (f - first()) * 22, 60, 16, title);
            // strength (field 2) and the random range take a minus sign; length and period are never negative
            box.setFilter(s -> s.matches(field >= 2 ? "-?\\d{0,6}" : "\\d{0,5}"));
            box.setResponder(s -> {
                if (loading || s.isEmpty() || s.equals("-")) return;
                int min = field >= 2 ? SignalNetwork.MIN_SIGNAL : 0;
                click(SignalGateMenu.timerButton(field, Math.max(min, Math.min(Short.MAX_VALUE, Integer.parseInt(s)))));
            });
            boxes[f] = addRenderableWidget(box);
        }
    }

    @Override
    protected void containerTick() {
        // data slots arrive after init, so the boxes follow them whenever they are not being typed in
        if (first() >= 0)
            for (int f = first(); f < first() + count(); f++) if (!boxes[f].isFocused()) {
                loading = true;
                boxes[f].setValue(Integer.toString(menu.slot(3 + f)));
                loading = false;
            }
        for (int p = 0; p <= menu.op.inputs(); p++) {
            int ch = menu.slot(p);
            Component value = ch < 0 ? Component.translatable("gui.int16stone.gate.all")
                    : Component.translatable("color.minecraft." + DyeColor.byId(ch).getName()).withColor(DyeColor.byId(ch).getTextColor());
            buttons[p].setMessage(Component.empty().append(p == menu.op.inputs() ? portName("out") : portName(menu.op.port(p)))
                    .append(": ").append(value));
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
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        if (first() < 0) return;
        int y = 32 + (menu.op.inputs() + 1) * 22;
        String[] names = {"length", "period", "strength", "min", "max"};
        for (int f = first(); f < first() + count(); f++) g.drawString(font, portName(names[f]), 8, y + (f - first()) * 22, 0xFFFFFF, false);
    }
}
