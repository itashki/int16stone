package com.int16stone.client;

import com.int16stone.CardSignals;
import com.int16stone.CardUploadPayload;
import com.int16stone.HeldCardMenu;
import com.int16stone.Int16stoneConfig;
import com.int16stone.PunchCardItem;
import com.int16stone.SignalNetwork;
import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Punch Card Table's editor: a list of the held card's steps, edited here and written onto the card by Save. A
 * Punch Tape shows one channel's column at a time (the channel button picks it); Insert, Add and Delete act on whole
 * steps, a new step being 0 on the other channels. The name box renames the card on Save. Scroll with the wheel (shift for a page) or drag the bar.
 */
public class PunchCardTableScreen extends AbstractContainerScreen<HeldCardMenu> {
    private static final int ROWS = 10, ROW_H = 11, LIST_X = 8, LIST_Y = 18, LIST_W = 150, BAR_X = LIST_X + LIST_W + 2;
    private final ShortArrayList values = new ShortArrayList();
    private CardSignals loaded; // what the held card held when the list was last loaded from it
    private String loadedName = ""; // and its name then
    private boolean dirty, dragging;
    private int pending; // ticks left to wait, after a save, for the held card to show what was saved
    private int selected = -1, scroll;
    private Component status = Component.empty();
    private int statusColor = 0xFFFFFF;
    private EditBox value, name;
    private Button set, insert, add, delete, clear, save, channelButton;
    private int width = 1, channel; // signals to a step of the held card, and the tape channel shown

    public PunchCardTableScreen(HeldCardMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 200;
        imageHeight = 218;
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("gui.int16stone.card_table." + key, args);
    }

    @Override
    protected void init() {
        super.init();
        int y = topPos + LIST_Y + ROWS * ROW_H + 6;
        value = new EditBox(font, leftPos + 8, y + 2, 58, 16, text("value"));
        value.setFilter(s -> s.matches("-?\\d{0,5}"));
        addRenderableWidget(value);
        set = addRenderableWidget(Button.builder(text("set"), b -> set()).bounds(leftPos + 70, y, 40, 20).build());
        insert = addRenderableWidget(Button.builder(text("insert"), b -> insert()).bounds(leftPos + 112, y, 40, 20).build());
        add = addRenderableWidget(Button.builder(text("add"), b -> add()).bounds(leftPos + 154, y, 38, 20).build());
        delete = addRenderableWidget(Button.builder(text("delete"), b -> delete()).bounds(leftPos + 8, y + 22, 58, 20).build());
        clear = addRenderableWidget(Button.builder(text("clear"), b -> clear()).bounds(leftPos + 70, y + 22, 58, 20).build());
        save = addRenderableWidget(Button.builder(text("save"), b -> save()).bounds(leftPos + 132, y + 22, 60, 20).build());
        String typed = name == null ? loadedName : name.getValue(); // a resize keeps an unsaved name
        name = new EditBox(font, leftPos + 8, y + 46, 184, 16, text("name"));
        name.setMaxLength(PunchCardItem.MAX_NAME);
        name.setHint(text("name").withColor(0x888888));
        name.setValue(typed);
        name.setResponder(s -> {
            if (!s.equals(loadedName)) {
                dirty = true;
                say(text("unsaved"), 0xFFFF55);
            }
        });
        addRenderableWidget(name);
        channelButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            channel = (channel + (Screen.hasShiftDown() ? 15 : 1)) % 16;
            if (selected >= 0) value.setValue(String.valueOf(cell(selected)));
        }).bounds(leftPos + imageWidth - 60, topPos + 3, 52, 12).build());
        setInitialFocus(value);
    }

    private int rows() {
        return values.size() / width;
    }

    /** The signal shown for step {@code i}. */
    private short cell(int i) {
        return values.getShort(i * width + (width == 1 ? 0 : channel));
    }

    /** Puts a step of {@code v} on the shown channel (0 on the others) at step {@code at}. */
    private void addStep(int at, short v) {
        short[] step = new short[width];
        step[width == 1 ? 0 : channel] = v;
        values.addElements(at * width, step);
    }

    /** The value in the box, or null (with a message) when it is not an int16. */
    private Short typed() {
        String s = value.getValue();
        try {
            int v = Integer.parseInt(s);
            if (v >= SignalNetwork.MIN_SIGNAL && v <= SignalNetwork.MAX_SIGNAL) return (short) v;
        } catch (NumberFormatException ignored) {
        }
        say(text("bad_value", SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL), 0xFF5555);
        return null;
    }

    private boolean room() {
        if (values.size() + width <= Int16stoneConfig.maxCardSteps()) return true;
        say(text("full", Int16stoneConfig.maxCardSteps() / width), 0xFF5555);
        return false;
    }

    private void edited(int select) {
        dirty = true;
        selected = values.isEmpty() ? -1 : Mth.clamp(select, -1, rows() - 1);
        if (selected >= 0) show(selected);
        say(text("unsaved"), 0xFFFF55);
    }

    private void set() {
        Short v = typed();
        if (v == null || selected < 0) return;
        values.set(selected * width + (width == 1 ? 0 : channel), (short) v);
        edited(selected);
    }

    private void insert() {
        Short v = typed();
        if (v == null || !room()) return;
        int at = selected < 0 ? rows() : selected;
        addStep(at, v);
        edited(at + 1 < rows() && selected >= 0 ? at + 1 : at); // keep inserting before the same step
    }

    private void add() {
        Short v = typed();
        if (v == null || !room()) return;
        addStep(rows(), v);
        edited(rows() - 1);
    }

    private void delete() {
        if (selected < 0) return;
        values.removeElements(selected * width, (selected + 1) * width);
        edited(Math.min(selected, rows() - 1));
    }

    private void clear() {
        values.clear();
        edited(-1);
    }

    private void save() {
        CardSignals card = CardSignals.of(values.toShortArray());
        long wait = com.int16stone.Uploads.hold(card.size() * 2L);
        if (wait > 0) { // not sent: the list stays unsaved
            say(com.int16stone.Uploads.waitMessage(wait), 0xFF5555);
            return;
        }
        PacketDistributor.sendToServer(new CardUploadPayload(card, java.util.Optional.of(name.getValue())));
        dirty = false;
        loaded = card;
        loadedName = net.minecraft.util.StringUtil.filterText(name.getValue()).strip(); // as the server names the card
        pending = 40; // the held card catches up when the server has written it; until then keep the list and name
        say(text("saved", rows()), 0xFFFFFF);
    }

    private void say(Component text, int color) {
        status = text;
        statusColor = color;
    }

    /** Scrolls so row {@code i} is in view. */
    private void show(int i) {
        if (i < scroll) scroll = i;
        else if (i >= scroll + ROWS) scroll = i - ROWS + 1;
    }

    private int maxScroll() {
        return Math.max(0, rows() - ROWS);
    }

    @Override
    protected void containerTick() {
        var held = minecraft.player.getMainHandItem();
        boolean card = held.getItem() instanceof PunchCardItem;
        CardSignals now = card ? PunchCardItem.signals(held) : null;
        if (pending > 0) pending = card && now.equals(loaded) && PunchCardItem.name(held).equals(loadedName) ? 0 : pending - 1;
        if (!dirty && pending == 0 && card && !PunchCardItem.name(held).equals(loadedName)) {
            loadedName = PunchCardItem.name(held);
            name.setValue(loadedName);
        }
        if (!dirty && pending == 0 && card && (!now.equals(loaded) || width != PunchCardItem.width(held))) {
            width = PunchCardItem.width(held);
            values.clear();
            values.addElements(0, now.values(), 0, now.size() - now.size() % width); // whole steps only
            loaded = now;
            selected = Math.min(selected, rows() - 1);
            scroll = Math.min(scroll, maxScroll());
        }
        if (!card && !dirty) say(text("hold"), 0xAAAAAA);
        set.active = delete.active = selected >= 0;
        save.active = card && dirty;
        clear.active = !values.isEmpty();
        insert.active = add.active = true;
        channelButton.visible = width > 1;
        channelButton.setMessage(Component.translatable("gui.int16stone.card_table.channel", channel)
                .withColor(net.minecraft.world.item.DyeColor.byId(channel).getTextColor()));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = leftPos + LIST_X, y = topPos + LIST_Y;
        if (mx >= x && mx < x + LIST_W && my >= y && my < y + ROWS * ROW_H) {
            int i = scroll + (int) (my - y) / ROW_H;
            if (i < rows()) {
                selected = i == selected ? -1 : i;
                if (selected >= 0) value.setValue(String.valueOf(cell(selected)));
            }
            return true;
        }
        if (mx >= leftPos + BAR_X && mx < leftPos + BAR_X + 6 && my >= y && my < y + ROWS * ROW_H) {
            dragging = true;
            drag(my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void drag(double my) {
        double f = (my - topPos - LIST_Y) / (ROWS * ROW_H);
        scroll = Mth.clamp((int) Math.round(f * maxScroll()), 0, maxScroll());
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            drag(my);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int step = Screen.hasShiftDown() ? ROWS : 1;
        scroll = Mth.clamp(scroll - (int) Math.signum(dy) * step, 0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256) return super.keyPressed(key, scan, mods);
        if ((key == 257 || key == 335) && value.isFocused()) { // Enter: set the selected signal, else add one
            if (selected >= 0) set();
            else add();
            return true;
        }
        EditBox box = name.isFocused() ? name : value;
        return box.keyPressed(key, scan, mods) || box.canConsumeInput() || super.keyPressed(key, scan, mods);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF222222);
        int x = leftPos + LIST_X, y = topPos + LIST_Y, h = ROWS * ROW_H;
        g.fill(x, y, x + LIST_W, y + h, 0xFF000000);
        if (values.isEmpty()) g.drawWordWrap(font, text("empty"), x + 4, y + 4, LIST_W - 8, 0x888888);
        for (int r = 0; r < ROWS && scroll + r < rows(); r++) {
            int i = scroll + r, ry = y + r * ROW_H;
            if (i == selected) g.fill(x, ry, x + LIST_W, ry + ROW_H, 0xFF555555);
            g.drawString(font, "#" + (i + 1), x + 4, ry + 2, 0x888888, false);
            String v = String.valueOf(cell(i));
            g.drawString(font, v, x + LIST_W - 4 - font.width(v), ry + 2, 0xFFFFFF, false);
        }
        // the scroll bar
        g.fill(leftPos + BAR_X, y, leftPos + BAR_X + 6, y + h, 0xFF000000);
        int knob = Math.max(8, rows() <= ROWS ? h : h * ROWS / rows());
        int ky = y + (maxScroll() == 0 ? 0 : (h - knob) * scroll / maxScroll());
        g.fill(leftPos + BAR_X + 1, ky, leftPos + BAR_X + 5, ky + knob, 0xFF888888);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        String count = rows() + " / " + Int16stoneConfig.maxCardSteps() / width;
        // the count shares the bottom line with the status, since a tape's channel button takes the top right
        g.drawString(font, count, imageWidth - 8 - font.width(count), imageHeight - 12, 0xAAAAAA, false);
        g.drawString(font, font.substrByWidth(status, imageWidth - 24 - font.width(count)).getString(), 8, imageHeight - 12, statusColor, false);
    }
}
