package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.Circuit;
import com.int16stone.CircuitEditPayload;
import com.int16stone.GateOp;
import com.int16stone.SignalCircuitBlockEntity;
import com.int16stone.SignalCircuitMenu;
import com.int16stone.SignalGateMenu;
import com.int16stone.SignalNetwork;
import java.util.Arrays;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LevelRenderer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Signal Circuit editor: a local design copy, a name box by the title and two tabs; it opens on the Circuit tab. */
public class SignalCircuitScreen extends AbstractContainerScreen<SignalCircuitMenu> {
    protected Circuit design = new Circuit();
    private net.minecraft.nbt.CompoundTag applied; // the menu design this screen last took
    protected boolean sidesTab = false;
    private EditBox nameBox;
    private static final int VIEW_SCALE = 40;
    private double yaw = 30, pitch = 25, dragged;
    private boolean pressed;
    private int hovered = -1;
    // Circuit tab state (all client-only)
    private static final int NW = CircuitWires.NW, PAL = GateOp.values().length; // node width; palette index of the emitter
    private record Pin(boolean source, int id, int port, int x, int y) {}
    private double panX, panY; // as dragged; the view itself moves in lattice steps, see pan()
    private int channel = -1, paletteDrag = -1; // paletteDrag: item(k) index being dragged from the palette
    private Pin wireStart; // pin a wire drag began on; null when not wiring
    private CircuitWires routes; // the wires as last routed
    private int[] routed; // what they were routed from: the view, the nodes' places and kinds, the wires
    private long routedAt, routeTime; // when (nanoTime), and how long it took
    private boolean panning;
    private int sel = -1; // selected node (settings panel)
    private final EditBox[] boxes = new EditBox[SignalGateMenu.INPUTS];
    private boolean loading;
    private int dragNode = -1;
    private double grabX, grabY, panGrabX, panGrabY; // where the mouse took hold: inside the dragged node, and of the view
    private boolean dragMoved;
    private final int[][] liveIn = new int[6][16]; // live terminal inputs (NONE until the first payload)
    private boolean[] hasLive = new boolean[0]; // per local node: a live entry with the same id exists

    public SignalCircuitScreen(SignalCircuitMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 320;
        imageHeight = 234; // the last 28 px: the selected node's settings, a label over each box
        inventoryLabelY = -100;
    }

    /** Takes each design the server sends (the first one makes the editor live): drops a drag or wire in progress, keeps the selection if its node survives. */
    @Override
    protected void containerTick() {
        ticks++;
        if (menu.design != null && menu.design != applied) apply();
        // a typed name goes once the player pauses or leaves the box, not with every key
        if (nameDirty && (!nameBox.isFocused() || ticks - nameEditedAt >= NAME_DELAY)) send(); else if (unsent) send();
    }

    private void apply() {
        unsent = false; // the server's design replaces the local one
        int selId = sel >= 0 && sel < design.nodes.size() ? design.nodes.get(sel).id : -1;
        applied = menu.design;
        design = SignalCircuitBlockEntity.read(applied);
        dragNode = -1;
        wireStart = null;
        paletteDrag = -1;
        sel = -1;
        if (nameDirty || ticks - nameEditedAt < NAME_HOLD) {
            // the player is typing: the box wins over a name the server echoes back late, and goes up if it differs
            String typed = SignalCircuitBlockEntity.cleanName(nameBox.getValue());
            if (!typed.equals(design.name)) {
                design.name = typed;
                nameDirty = true;
            }
        } else if (!design.name.equals(nameBox.getValue().strip())) {
            loading = true;
            nameBox.setValue(design.name);
            loading = false;
        }
        for (int i = 0; selId >= 0 && i < design.nodes.size(); i++) if (design.nodes.get(i).id == selId) sel = i;
        updateBoxes();
    }

    /** Ticks a typed name waits for the next key before it is sent. */
    private static final int NAME_DELAY = 10;
    /** Ticks after the last key in which the box still wins over a name the server echoes. */
    private static final int NAME_HOLD = 40;
    private int ticks, nameEditedAt = -NAME_HOLD;
    private boolean nameDirty; // the name box changed since the design was last sent

    private boolean unsent; // an edit held back by the upload limit; it goes with the next one, or once there is room

    /** Posts the whole local design to the server, now or as soon as the upload limit ({@link com.int16stone.Uploads}) has room. */
    protected void send() {
        if (applied == null) return;
        nameDirty = false; // the design carries the typed name
        net.minecraft.nbt.CompoundTag tag = SignalCircuitBlockEntity.write(design);
        unsent = com.int16stone.Uploads.hold(com.int16stone.Uploads.wireBytes(tag)) > 0;
        if (!unsent) PacketDistributor.sendToServer(new CircuitEditPayload(menu.pos, tag));
    }

    /** Sends the last edit if it was held back (by the upload limit or a name still being typed): the server's own limit has the final word. */
    private void flush() {
        if ((unsent || nameDirty) && applied != null) PacketDistributor.sendToServer(new CircuitEditPayload(menu.pos, SignalCircuitBlockEntity.write(design)));
        unsent = nameDirty = false;
    }

    @Override
    public void onClose() {
        flush(); // before the close packet: the server takes edits only while the menu is open
        super.onClose();
    }

    @Override
    public void removed() {
        flush();
        super.removed();
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.int16stone.circuit.tab.sides"), b -> setTab(true))
                .bounds(leftPos + 8, topPos + 18, 60, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.int16stone.circuit.tab.circuit"), b -> setTab(false))
                .bounds(leftPos + 72, topPos + 18, 60, 16).build());
        for (int f = 0; f < boxes.length; f++) {
            int field = f;
            EditBox box = new EditBox(font, leftPos + 8 + f * 104, topPos + 215, 60, 14, title);
            box.setResponder(s -> edit(field, s));
            boxes[f] = addRenderableWidget(box);
        }
        nameBox = new EditBox(font, leftPos + 16 + font.width(title), topPos + 3, 150, 12, Component.translatable("gui.int16stone.circuit.name"));
        nameBox.setMaxLength(com.int16stone.Circuit.MAX_NAME);
        nameBox.setHint(Component.translatable("gui.int16stone.circuit.name").withColor(0x888888));
        nameBox.setValue(design.name);
        nameBox.setResponder(s -> {
            if (loading) return;
            design.name = SignalCircuitBlockEntity.cleanName(s);
            nameDirty = true;
            nameEditedAt = ticks;
        });
        addRenderableWidget(nameBox);
        setTab(sidesTab);
    }

    /** The input ports of a gate that have a setting, in order: box k edits port k of this list. An emitter has none (its box is its value). */
    private static List<Integer> settingPorts(Circuit.Node n) {
        List<Integer> l = new ArrayList<>();
        for (int p = 0; !n.emitter && p < n.op.inputs(); p++) if (n.op.hasSetting(p)) l.add(p);
        return l;
    }

    /** Applies a typed number of box {@code f} to the selected emitter or gate node, then sends. */
    private void edit(int f, String s) {
        if (loading || sel < 0 || sel >= design.nodes.size()) return;
        Circuit.Node n = design.nodes.get(sel);
        int v;
        try {
            v = Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return; // empty or a lone minus: wait for more
        }
        List<Integer> ports = settingPorts(n);
        if (n.emitter) design.setEmitter(sel, v);
        else if (f < ports.size()) design.setSetting(sel, ports.get(f), v);
        else return;
        send();
    }

    /** Shows the boxes that fit the selected node and fills them from the design. */
    private void updateBoxes() {
        Circuit.Node n = !sidesTab && sel >= 0 && sel < design.nodes.size() ? design.nodes.get(sel) : null;
        loading = true;
        List<Integer> ports = n == null ? List.of() : settingPorts(n);
        for (int f = 0; f < boxes.length; f++) {
            boxes[f].visible = boxes[f].active = n != null && (n.emitter ? f == 0 : f < ports.size());
            if (!boxes[f].visible) continue;
            // a signal value takes a minus sign; a count of ticks is never negative
            boolean signed = n.emitter || n.op.signed(ports.get(f));
            boxes[f].setFilter(signed ? s -> s.matches("-?\\d{0,5}") : s -> s.matches("\\d{0,5}"));
            boxes[f].setValue(Integer.toString(n.emitter ? n.value : n.settings[ports.get(f)]));
        }
        loading = false;
    }

    private void setTab(boolean sides) {
        sidesTab = sides;
        updateBoxes();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF222222);
        if (sidesTab) renderSides(g, mouseX, mouseY);
        else renderCircuit(g, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256) return super.keyPressed(key, scan, mods);
        return getFocused() instanceof EditBox b && (b.keyPressed(key, scan, mods) || b.canConsumeInput()) || super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (paletteDrag >= 0) {
            g.pose().translate(0, 0, 400);
            icon(g, item(paletteDrag), mouseX - 8, mouseY - 8);
            g.pose().translate(0, 0, -400);
        }
        if (!sidesTab && tip(mouseX, mouseY) instanceof Component c) g.renderTooltip(font, c, mouseX, mouseY);
    }

    // ---- Circuit tab ----

    private static Component chanName(int ch) {
        return ch < 0 ? Component.translatable("gui.int16stone.gate.all")
                : Component.translatable("color.minecraft." + DyeColor.byId(ch).getName()).withColor(DyeColor.byId(ch).getTextColor());
    }

    /** Palette index to item: gate ops, {@link #PAL} the emitter. */
    private static Item item(int k) {
        return k == PAL ? Int16stone.SIGNAL_EMITTER_ITEM.get() : Int16stone.GATE_ITEMS.get(k).get();
    }

    /** Draws a kind as its plate's top texture (seen from above, not the 3D item). */
    private static void icon(GuiGraphics g, Item item, int x, int y) {
        String id = BuiltInRegistries.ITEM.getKey(item).getPath();
        g.blit(ResourceLocation.fromNamespaceAndPath("int16stone", "textures/block/" + id + ".png"), x, y, 0, 0, 16, 16, 16, 16);
    }

    private static Item itemOf(Circuit.Node n) {
        return item(n.emitter ? PAL : n.op.ordinal());
    }

    /** The placeable kinds the player owns (all of them in creative); the Empty Gate is not among them. */
    private List<Integer> palette() {
        List<Integer> l = new ArrayList<>();
        for (int k = 0; k <= PAL; k++)
            if ((k == PAL || GateOp.values()[k].inCircuit()) && (minecraft.player.getAbilities().instabuild || minecraft.player.getInventory().contains(new ItemStack(item(k))))) l.add(k);
        return l;
    }

    /** The view's shift along one axis: what was dragged, moved to the wires' lattice so that the terminals stay on it. */
    private static int pan(double dragged) {
        return CircuitWires.snap((int) Math.round(dragged));
    }

    private int ox() { return leftPos + 160 + pan(panX); }

    private int oy() { return topPos + 100 + pan(panY); }

    /** Where a node is drawn: on the lattice, wherever an older design left it. */
    private int nx(Circuit.Node n) { return ox() + CircuitWires.snap(n.x); }

    private int ny(Circuit.Node n) { return oy() + CircuitWires.snap(n.y); }

    private boolean inField(double mx, double my) {
        return mx >= leftPos + 40 && mx < leftPos + 280 && my >= topPos + 40 && my < topPos + 160;
    }

    /** The field and the strips beside it, where the terminals' wires fan out. */
    private boolean inWires(double mx, double my) {
        return mx >= leftPos + 26 && mx < leftPos + 294 && my >= topPos + 40 && my < topPos + 160;
    }

    private static int nodeH(Circuit.Node n) {
        return CircuitWires.nodeH(n);
    }

    private List<Pin> pins() {
        List<Pin> l = new ArrayList<>();
        for (int s = 0; s < 6; s++) {
            int y = oy() + CircuitWires.termY(s, pan(panY));
            l.add(new Pin(true, -s - 1, 0, ox() + CircuitWires.termX(true, pan(panX)), y));
            l.add(new Pin(false, -s - 1, 0, ox() + CircuitWires.termX(false, pan(panX)), y));
        }
        for (int i = 0; i < design.nodes.size(); i++) {
            Circuit.Node n = design.nodes.get(i);
            int x = nx(n), y = ny(n);
            l.add(new Pin(true, i, 0, x + NW, y + CircuitWires.outY(n)));
            for (int p = 0; !n.emitter && p < n.op.inputs(); p++) l.add(new Pin(false, i, p, x, y + CircuitWires.inY(n, p)));
        }
        return l;
    }

    /** The wires' routes; found again only when the view, a node or a wire has changed. */
    private CircuitWires routes() {
        int n = design.nodes.size(), m = design.wires.size(), k = 2;
        int[] key = new int[2 + n * 3 + m * 4], colors = new int[m];
        key[0] = pan(panX);
        key[1] = pan(panY);
        for (Circuit.Node node : design.nodes) {
            key[k++] = CircuitWires.snap(node.x);
            key[k++] = CircuitWires.snap(node.y);
            key[k++] = node.emitter ? -1 : node.op.ordinal();
        }
        for (int i = 0; i < m; i++) {
            Circuit.Wire w = design.wires.get(i);
            key[k++] = w.from();
            key[k++] = w.to();
            key[k++] = w.port();
            key[k++] = w.channel();
            colors[i] = wireColor(w.from() < 0 || w.to() < 0, w.channel());
        }
        // while a node or the view is dragged the wires stay the same ones, so a design that is slow to route may lag behind the mouse:
        // routing takes a fifth of the time at most
        boolean wait = (dragNode >= 0 || panning) && routes != null && routes.paths.length == m && System.nanoTime() - routedAt < 4 * routeTime;
        if (routes == null || !Arrays.equals(key, routed) && !wait) {
            long start = System.nanoTime();
            routed = key;
            routes = CircuitWires.route(design, pan(panX), pan(panY), colors);
            routedAt = System.nanoTime();
            routeTime = routedAt - start;
        }
        return routes;
    }

    /** The wires to light up: those at the pin or the node under the mouse, else the ones running under it; null for none. */
    private boolean[] hot(int mx, int my) {
        if (wireStart != null || dragNode >= 0 || paletteDrag >= 0) return null;
        Pin p = pinAt(mx, my);
        int n = p == null ? nodeAt(mx, my) : -1;
        if (p == null && n < 0) return inWires(mx, my) ? routes().at(mx, my, ox(), oy()) : null;
        boolean[] hot = new boolean[design.wires.size()];
        boolean any = false;
        for (int i = 0; i < hot.length; i++) {
            Circuit.Wire w = design.wires.get(i);
            hot[i] = p == null ? w.from() == n || w.to() == n : p.source ? w.from() == p.id : w.to() == p.id && (p.id < 0 || w.port() == p.port);
            any |= hot[i];
        }
        return any ? hot : null;
    }

    private Pin pinAt(double mx, double my) {
        for (Pin p : pins())
            if (Math.abs(mx - p.x) <= 4 && Math.abs(my - p.y) <= 4 && (p.id < 0 || inField(mx, my))) return p;
        return null;
    }

    private int nodeAt(double mx, double my) {
        if (!inField(mx, my)) return -1;
        for (int i = design.nodes.size() - 1; i >= 0; i--) {
            Circuit.Node n = design.nodes.get(i);
            if (mx >= nx(n) && mx < nx(n) + NW && my >= ny(n) && my < ny(n) + nodeH(n)) return i;
        }
        return -1;
    }

    /** ARGB of a wire: dye colour or the all-channel ribbon on a terminal end, white node to node. */
    private static int wireColor(boolean terminalEnd, int channel) {
        return !terminalEnd ? 0xFFFFFFFF : channel < 0 ? CircuitWires.MULTI : 0xFF000000 | DyeColor.byId(channel).getTextColor();
    }

    /** Left edge of channel swatch {@code i}; they sit where the old channel button was. */
    private int swatchX(int i) {
        return leftPos + 140 + i * 10;
    }

    private int swatchAt(double mx, double my) {
        int i = ((int) mx - leftPos - 140) / 10;
        return !sidesTab && mx >= leftPos + 140 && i < 17 && my >= topPos + 18 && my < topPos + 34 ? (i == 16 ? -1 : i) : -2;
    }

    /** Copies the menu's live arrays onto the local design: nodes by id (never by index), inputs from the 96 values. */
    private void syncLive() {
        for (int[] r : liveIn) Arrays.fill(r, SignalNetwork.NONE);
        hasLive = new boolean[design.nodes.size()];
        int[] ids = menu.liveIds;
        for (int i = 0; i < hasLive.length; i++) {
            Circuit.Node n = design.nodes.get(i);
            n.output = SignalNetwork.NONE;
            for (int k = 0; ids != null && k < ids.length; k++)
                if (ids[k] == n.id) {
                    n.output = menu.liveOutputs[k];
                    hasLive[i] = true;
                }
        }
        if (menu.liveInputs != null) for (int s = 0; s < 6; s++) System.arraycopy(menu.liveInputs, s * 16, liveIn[s], 0, 16);
    }

    private static String val(int v) {
        return v == SignalNetwork.NONE ? "-" : Integer.toString(v);
    }

    private void renderCircuit(GuiGraphics g, int mouseX, int mouseY) {
        syncLive();
        List<Pin> pins = pins();
        for (int s = 0; s < 6; s++) {
            ResourceLocation tex = ResourceLocation.fromNamespaceAndPath("int16stone", "textures/block/circuit_sign_" + Circuit.CircuitSign.values()[s].name().toLowerCase() + ".png");
            g.blit(tex, leftPos + 8, topPos + 40 + s * 20, 0, 0, 16, 16, 16, 16);
            g.blit(tex, leftPos + 296, topPos + 40 + s * 20, 0, 0, 16, 16, 16, 16);
        }
        // the wires' ground reaches the sign columns; the field, where the nodes are, is marked off inside it
        g.fill(leftPos + 26, topPos + 40, leftPos + 294, topPos + 160, 0xFF111111);
        g.fill(leftPos + 39, topPos + 40, leftPos + 40, topPos + 160, 0xFF2A2A2A);
        g.fill(leftPos + 280, topPos + 40, leftPos + 281, topPos + 160, 0xFF2A2A2A);
        g.enableScissor(leftPos + 26, topPos + 40, leftPos + 294, topPos + 160);
        g.drawManaged(() -> routes().draw(g::fill, ox(), oy(), hot(mouseX, mouseY))); // one batch, not a draw call per piece of wire
        g.disableScissor();
        g.enableScissor(leftPos + 40, topPos + 40, leftPos + 280, topPos + 160);
        for (int i = 0; i < design.nodes.size(); i++) {
            Circuit.Node n = design.nodes.get(i);
            int x = nx(n), y = ny(n);
            g.fill(x, y, x + NW, y + nodeH(n), i == sel ? 0xFFFFFF55 : 0xFF888888);
            g.fill(x + 1, y + 1, x + NW - 1, y + nodeH(n) - 1, 0xFF333333);
            icon(g, itemOf(n), x + 10, y + (nodeH(n) - 16) / 2);
            if (hasLive[i]) g.drawString(font, val(n.output), x + 2, y - 9, 0xFF55FF55, false);
            if (n.op == GateOp.TIMER) {
                int[] in = design.nodeInputs(i, liveIn), w = GateOp.timerWindow(in[0], in[1]);
                int by = y + nodeH(n) + 1, mk = x + (int) (minecraft.level.getGameTime() % w[1]) * NW / w[1];
                g.fill(x, by, x + NW, by + 3, 0xFF555555);
                g.fill(x, by, x + NW * w[0] / w[1], by + 3, 0xFF55AA55);
                if (hasLive[i]) g.fill(mk, by - 1, mk + 1, by + 4, 0xFFFFFFFF);
            }
        }
        g.disableScissor();
        if (wireStart != null) { // the wire being dragged lies over the nodes: it is not routed yet
            Pin end = pinAt(mouseX, mouseY);
            boolean term = wireStart.id < 0 || end != null && end.source != wireStart.source && end.id < 0;
            // from the source end, as the wire will run: a ribbon's strands keep their sides
            int[] path = wireStart.source ? CircuitWires.elbow(wireStart.x, wireStart.y, mouseX, mouseY) : CircuitWires.elbow(mouseX, mouseY, wireStart.x, wireStart.y);
            g.enableScissor(leftPos + 26, topPos + 40, leftPos + 294, topPos + 160);
            for (int layer = 0; layer < 2; layer++) CircuitWires.stroke(g::fill, path, wireColor(term, channel), layer == 0, false);
            g.disableScissor();
        }
        for (int i = 0; i < 17; i++) {
            int x = swatchX(i), c = i == 16 ? -1 : i;
            if (c == channel) g.fill(x - 1, topPos + 22, x + 9, topPos + 32, 0xFFFFFFFF);
            if (c < 0) CircuitWires.swatch(g::fill, x, topPos + 23, 8);
            else g.fill(x, topPos + 23, x + 8, topPos + 31, 0xFF000000 | DyeColor.byId(c).getTextColor());
        }
        Pin hot = pinAt(mouseX, mouseY);
        for (Pin p : pins) if (p.id < 0 || inField(p.x, p.y)) g.fill(p.x - 2, p.y - 2, p.x + 3, p.y + 3, p.equals(hot) ? 0xFFFFFF55 : 0xFFFFFFFF);
        if (boxes[0].visible) {
            Circuit.Node n = design.nodes.get(sel);
            List<Integer> ports = settingPorts(n);
            for (int f = 0; f < boxes.length && boxes[f].visible; f++)
                g.drawString(font, Component.translatable(n.emitter ? "gui.int16stone.circuit.value"
                        : "gui.int16stone.gate.port." + n.op.port(ports.get(f)).toLowerCase(Locale.ROOT)), leftPos + 8 + f * 104, topPos + 204, 0xFFFFFF, false);
        }
        List<Integer> pal = palette();
        for (int i = 0; i < pal.size(); i++) {
            int x = leftPos + 8 + i % 16 * 18, y = topPos + 166 + i / 16 * 18;
            icon(g, item(pal.get(i)), x, y);
        }
    }

    /** Hover text for a pin, a node or a palette item. */
    private Component tip(int mx, int my) {
        if (swatchAt(mx, my) > -2) return chanName(swatchAt(mx, my));
        Pin p = pinAt(mx, my);
        if (p != null) {
            Component name = p.id < 0 ? Component.translatable("gui.int16stone.circuit.sign." + Circuit.CircuitSign.values()[-p.id - 1].name().toLowerCase())
                    : Component.translatable("gui.int16stone.gate.port." + (p.source ? "out" : design.nodes.get(p.id).op.port(p.port).toLowerCase()));
            MutableComponent t = Component.empty().append(name);
            String sep = ": ";
            if (p.id < 0)
                for (Circuit.Wire w : design.wires)
                    if (p.source ? w.from() == p.id : w.to() == p.id) {
                        t.append(sep).append(chanName(w.channel())).append(" = " + val(design.wireValue(w, liveIn)));
                        sep = ", ";
                    }
            if (p.id >= 0 && !p.source) t.append(": " + val(design.nodeInputs(p.id, liveIn)[p.port]));
            return t;
        }
        int n = nodeAt(mx, my);
        if (n >= 0) return itemOf(design.nodes.get(n)).getDescription();
        boolean[] under = inWires(mx, my) ? routes().at(mx, my, ox(), oy()) : null;
        for (int i = 0; under != null && i < under.length; i++) {
            if (!under[i]) continue;
            // a net's wires all carry the one value; only a wire with a terminal end has a channel
            Circuit.Wire w = design.wires.get(i);
            Component value = Component.literal(val(design.wireValue(w, liveIn)));
            return w.from() >= 0 && w.to() >= 0 ? value : Component.empty().append(chanName(w.channel())).append(" = ").append(value);
        }
        List<Integer> pal = palette();
        int i = (mx - leftPos - 8) / 18 + (my - topPos - 166) / 18 * 16;
        if (mx >= leftPos + 8 && my >= topPos + 166 && (mx - leftPos - 8) / 18 < 16 && i >= 0 && i < pal.size()) return item(pal.get(i)).getDescription();
        return null;
    }

    private boolean clickCircuit(double mx, double my, int button) {
        Pin p = pinAt(mx, my);
        if (button == 0 && swatchAt(mx, my) > -2) channel = swatchAt(mx, my);
        else if (button == 0 && p != null) wireStart = p; else if (button == 1) {
            int n = nodeAt(mx, my);
            boolean[] cut = p == null && n < 0 && inWires(mx, my) ? routes().at((int) mx, (int) my, ox(), oy()) : null;
            if (p != null) design.clearPin(p.source, p.id, p.port);
            else if (n >= 0) design.removeNode(n);
            else if (cut != null) { // the wires running under the mouse: the ones that are lit
                List<Circuit.Wire> kept = new ArrayList<>();
                for (int i = 0; i < cut.length; i++) if (!cut[i]) kept.add(design.wires.get(i));
                design.wires = kept;
            } else return false;
            sel = -1;
            updateBoxes();
            send();
        } else if (button == 0 && p == null) {
            List<Integer> pal = palette();
            int col = (int) (mx - leftPos - 8) / 18, i = col + (int) (my - topPos - 166) / 18 * 16;
            if (mx >= leftPos + 8 && my >= topPos + 166 && col < 16 && i >= 0 && i < pal.size()) paletteDrag = pal.get(i);
            else if (nodeAt(mx, my) >= 0) {
                sel = dragNode = nodeAt(mx, my);
                grabX = mx - ox() - design.nodes.get(sel).x;
                grabY = my - oy() - design.nodes.get(sel).y;
                dragMoved = false;
                updateBoxes();
            } else if (inField(mx, my)) {
                sel = -1;
                updateBoxes();
            }
        } else if (button == 2) {
            panning = true;
            panGrabX = mx - panX;
            panGrabY = my - panY;
        } else return false;
        return true;
    }

    private int viewX() {
        return leftPos + imageWidth / 2;
    }

    private int viewY() {
        return topPos + 130;
    }

    /** The six neighbours of the centre block; faded to half alpha through the translucent shader colour when {@code faded}. */
    private void drawNeighbours(GuiGraphics g, com.mojang.blaze3d.vertex.PoseStack pose, MultiBufferSource buffers, boolean faded) {
        Minecraft mc = Minecraft.getInstance();
        if (faded) g.setColor(1, 1, 1, 0.5f);
        for (Direction d : Direction.values()) {
            BlockState st = mc.level.getBlockState(menu.pos.relative(d));
            pose.pushPose();
            pose.translate(d.getStepX(), d.getStepY(), d.getStepZ());
            if (faded) mc.getBlockRenderer().renderSingleBlock(st, pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    net.neoforged.neoforge.client.model.data.ModelData.EMPTY, RenderType.entityTranslucent(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS));
            else mc.getBlockRenderer().renderSingleBlock(st, pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        g.flush();
        g.setColor(1, 1, 1, 1);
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
        mc.getBlockRenderer().renderSingleBlock(mc.level.getBlockState(center), pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY);
        g.flush();
        drawNeighbours(g, pose, buffers, hovered >= 0);
        RenderSystem.disableDepthTest(); // signs and the highlight stay readable through the neighbours
        for (Direction d : Direction.values())
            if (CircuitFacePick.faces(yaw, pitch, d)) CircuitRenderer.drawSign(pose, buffers, design.signs[d.ordinal()], d, 0xF000F0);
        if (hovered >= 0) {
            Direction d = Direction.values()[hovered];
            // flat square on the face plane, just outside the centre block (which spans 0..1 here)
            float[] lo = new float[3], hi = new float[3];
            int[] step = {d.getStepX(), d.getStepY(), d.getStepZ()};
            for (int i = 0; i < 3; i++) {
                lo[i] = step[i] == 0 ? 0.02f : step[i] > 0 ? 1.005f : -0.005f;
                hi[i] = step[i] == 0 ? 0.98f : lo[i];
            }
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), lo[0], lo[1], lo[2], hi[0], hi[1], hi[2], 1, 1, 0, 1);
        }
        g.flush();
        RenderSystem.enableDepthTest();
        pose.popPose();
        if (hovered >= 0) {
            Direction d = Direction.values()[hovered];
            String sign = Circuit.CircuitSign.values()[design.signs[hovered]].name().toLowerCase();
            g.drawString(font, Component.literal(d.getName() + ": ").append(Component.translatable("gui.int16stone.circuit.sign." + sign)),
                    leftPos + 8, topPos + 40, 0xFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        // not super: AbstractContainerScreen always returns true, which would swallow every click below
        for (var c : children())
            if (c.mouseClicked(x, y, button)) {
                setFocused(c);
                return true;
            }
        if (applied == null) return false;
        if (!sidesTab) return clickCircuit(x, y, button);
        pressed = button == 0 || button == 1;
        dragged = 0;
        return pressed;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        // both follow the mouse's place, not its steps: the node (or the view) stays under the point it was taken by
        if (!sidesTab && button == 2 && panning) {
            panX = x - panGrabX;
            panY = y - panGrabY;
            return true;
        }
        if (button == 0 && dragNode >= 0 && dragNode < design.nodes.size()) {
            dragTo(x, y);
            return true;
        }
        if (!pressed) return super.mouseDragged(x, y, button, dx, dy);
        dragged += Math.abs(dx) + Math.abs(dy);
        yaw += dx * 0.8;
        pitch = Math.max(-90, Math.min(90, pitch + dy * 0.8));
        return true;
    }

    /** Puts the dragged node where the mouse now holds it, on the lattice. */
    private void dragTo(double x, double y) {
        Circuit.Node n = design.nodes.get(dragNode);
        int nx = CircuitWires.snap((int) Math.round(x - ox() - grabX)), ny = CircuitWires.snap((int) Math.round(y - oy() - grabY));
        dragMoved |= nx != n.x || ny != n.y;
        design.moveNode(dragNode, nx, ny);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 2) panning = false;
        if (paletteDrag >= 0 && button == 0) {
            if (inField(x, y) && design.addNode(paletteDrag == PAL ? null : GateOp.values()[paletteDrag], CircuitWires.snap((int) x - ox() - NW / 2), CircuitWires.snap((int) y - oy() - 8)) >= 0) send();
            paletteDrag = -1;
            return true;
        }
        if (wireStart != null && button == 0) {
            Pin to = pinAt(x, y), a = wireStart;
            wireStart = null;
            if (to != null && to.source != a.source) {
                Pin src = a.source ? a : to, snk = a.source ? to : a;
                if (design.connect(src.id, snk.id, snk.port, channel)) send();
            }
            return true;
        }
        if (dragNode >= 0 && button == 0) {
            if (dragMoved && dragNode < design.nodes.size()) dragTo(x, y);
            if (dragMoved) send();
            dragNode = -1;
            return true;
        }
        if (pressed && (button == 0 || button == 1)) {
            pressed = false;
            if (dragged < 3 && hovered >= 0) {
                int n = Circuit.CircuitSign.values().length; // right button cycles back
                design.setSign(hovered, (design.signs[hovered] + (button == 0 ? 1 : n - 1)) % n);
                send();
            }
            return true;
        }
        return super.mouseReleased(x, y, button);
    }
}
