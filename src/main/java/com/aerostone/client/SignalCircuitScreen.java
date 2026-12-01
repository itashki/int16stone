package com.aerostone.client;

import com.aerostone.Circuit;
import com.aerostone.CircuitEditPayload;
import com.aerostone.SignalCircuitBlockEntity;
import com.aerostone.SignalCircuitMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Signal Circuit editor shell: a local design copy and two tabs; the tab bodies come in later steps. */
public class SignalCircuitScreen extends AbstractContainerScreen<SignalCircuitMenu> {
    protected final Circuit design;
    protected boolean sidesTab = true;

    public SignalCircuitScreen(SignalCircuitMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 320;
        imageHeight = 220;
        inventoryLabelY = -100;
        design = inv.player.level().getBlockEntity(menu.pos) instanceof SignalCircuitBlockEntity be ? be.design() : new Circuit();
    }

    /** Posts the whole local design to the server. */
    protected void send() {
        PacketDistributor.sendToServer(new CircuitEditPayload(menu.pos, SignalCircuitBlockEntity.write(design)));
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.aerostone.circuit.tab.sides"), b -> sidesTab = true)
                .bounds(leftPos + 8, topPos + 18, 60, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.aerostone.circuit.tab.circuit"), b -> sidesTab = false)
                .bounds(leftPos + 72, topPos + 18, 60, 16).build());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF222222);
    }
}
