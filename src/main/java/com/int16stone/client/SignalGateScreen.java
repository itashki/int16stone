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
    private final Button[] buttons = new Button[SignalGateMenu.PORTS];
    private final EditBox[] boxes = new EditBox[SignalGateMenu.INPUTS]; // per input port, null without a setting
    private boolean loading; // setValue always fires the responder; a fill must not send

    public SignalGateScreen(SignalGateMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = menu.op == GateOp.TIMER ? 200 : 176; // room for the timer's "Signal strength" label
        imageHeight = 28 + (menu.op.inputs() + 1 + settings()) * 22;
    }

    static Component portName(String key) {
        return Component.translatable("gui.int16stone.gate.port." + key.toLowerCase(Locale.ROOT));
    }

    /** How many input ports have a setting; each gets a box under the port buttons. */
    private int settings() {
        int n = 0;
        for (int p = 0; p < menu.op.inputs(); p++) if (menu.op.hasSetting(p)) n++;
        return n;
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
            buttons[p].active = !(menu.op.merges() && p == 0); // the Bit Merger's input reads every channel
        }
        for (int p = 0, row = 0; p < menu.op.inputs(); p++) {
            boxes[p] = null;
            if (!menu.op.hasSetting(p)) continue;
            int port = p;
            EditBox box = new EditBox(font, leftPos + 110, topPos + 28 + (ports + row++) * 22, 60, 16, title);
            // a signal value takes a minus sign; a count of ticks is never negative
            boolean signed = menu.op.signed(p);
            box.setFilter(s -> s.matches(signed ? "-?\\d{0,6}" : "\\d{0,5}"));
            box.setResponder(s -> {
                if (loading || s.isEmpty() || s.equals("-")) return;
                int min = signed ? SignalNetwork.MIN_SIGNAL : 0;
                click(SignalGateMenu.settingButton(port, Math.max(min, Math.min(Short.MAX_VALUE, Integer.parseInt(s)))));
            });
            boxes[p] = addRenderableWidget(box);
        }
    }

    @Override
    protected void containerTick() {
        // data slots arrive after init, so the boxes follow them whenever they are not being typed in
        for (int p = 0; p < menu.op.inputs(); p++) if (boxes[p] != null && !boxes[p].isFocused()) {
            loading = true;
            boxes[p].setValue(Integer.toString(menu.setting(p)));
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
        int y = 32 + (menu.op.inputs() + 1) * 22;
        for (int p = 0; p < menu.op.inputs(); p++) {
            if (!menu.op.hasSetting(p)) continue;
            g.drawString(font, portName(menu.op.port(p)), 8, y, 0xFFFFFF, false);
            y += 22;
        }
    }
}
