package com.aerostone.client;

import com.aerostone.Circuit;
import com.aerostone.CircuitEditPayload;
import com.aerostone.SignalCircuitBlockEntity;
import com.aerostone.SignalCircuitMenu;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Signal Circuit editor shell: a local design copy and two tabs; the tab bodies come in later steps. */
public class SignalCircuitScreen extends AbstractContainerScreen<SignalCircuitMenu> {
    protected final Circuit design;
    protected boolean sidesTab = true;
    private static final int VIEW_SCALE = 40;
    private double yaw = 30, pitch = 25, dragged;
    private boolean pressed;
    private int hovered = -1;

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
        if (sidesTab) renderSides(g, mouseX, mouseY);
    }

    private int viewX() {
        return leftPos + imageWidth / 2;
    }

    private int viewY() {
        return topPos + 130;
    }

    /** The centre block and its six neighbours, rotated by {@code yaw}/{@code pitch}, with the centre's signs drawn over them. */
    private void renderSides(GuiGraphics g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        hovered = CircuitFacePick.pick(yaw, pitch, (mouseX - viewX()) / (double) VIEW_SCALE, -(mouseY - viewY()) / (double) VIEW_SCALE);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(viewX(), viewY(), 100);
        pose.scale(VIEW_SCALE, -VIEW_SCALE, VIEW_SCALE);
        pose.mulPose(Axis.XP.rotationDegrees((float) pitch));
        pose.mulPose(Axis.YP.rotationDegrees((float) yaw));
        pose.translate(-0.5, -0.5, -0.5);
        MultiBufferSource.BufferSource buffers = g.bufferSource();
        BlockPos center = menu.pos;
        for (Direction d : Direction.values()) {
            BlockState st = mc.level.getBlockState(center.relative(d));
            pose.pushPose();
            pose.translate(d.getStepX(), d.getStepY(), d.getStepZ());
            mc.getBlockRenderer().renderSingleBlock(st, pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        mc.getBlockRenderer().renderSingleBlock(mc.level.getBlockState(center), pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY);
        g.flush();
        RenderSystem.disableDepthTest(); // signs and the highlight stay readable through the neighbours
        for (Direction d : Direction.values())
            CircuitRenderer.drawSign(pose, buffers, design.signs[d.ordinal()], d, 0xF000F0);
        if (hovered >= 0) {
            Direction d = Direction.values()[hovered];
            float x = d.getStepX() * 0.51f, y = d.getStepY() * 0.51f, z = d.getStepZ() * 0.51f;
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), x + 0.02, y + 0.02, z + 0.02, x + 0.98, y + 0.98, z + 0.98, 1, 1, 0, 1);
        }
        g.flush();
        RenderSystem.enableDepthTest();
        pose.popPose();
        if (hovered >= 0) {
            Direction d = Direction.values()[hovered];
            String sign = Circuit.CircuitSign.values()[design.signs[hovered]].name().toLowerCase();
            g.drawString(font, Component.literal(d.getName() + ": ").append(Component.translatable("gui.aerostone.circuit.sign." + sign)),
                    leftPos + 8, topPos + 40, 0xFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        pressed = sidesTab && button == 0;
        dragged = 0;
        return pressed;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!pressed) return super.mouseDragged(x, y, button, dx, dy);
        dragged += Math.abs(dx) + Math.abs(dy);
        yaw += dx * 0.8;
        pitch = Math.max(-90, Math.min(90, pitch + dy * 0.8));
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (pressed && button == 0) {
            pressed = false;
            if (dragged < 3 && hovered >= 0) {
                design.setSign(hovered, (design.signs[hovered] + 1) % Circuit.CircuitSign.values().length);
                send();
            }
            return true;
        }
        return super.mouseReleased(x, y, button);
    }
}
