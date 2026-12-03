package com.int16stone.client;

import com.int16stone.CardSignals;
import com.int16stone.CardUploadPayload;
import com.int16stone.HeldCardMenu;
import com.int16stone.Int16stoneConfig;
import com.int16stone.PunchCard;
import com.int16stone.PunchCardItem;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Punch Card Archive: lists the {@code punch_cards/*.txt} files in the game folder, imports one onto the held card
 * or exports the held card. A file is plain text, signals separated by spaces, commas or new lines ({@link PunchCard#parse});
 * for a Punch Tape, one step per line with a signal per channel ({@link PunchCard#parseTape}). Export writes the card's
 * name in a comment line ({@link PunchCard#name}), and import gives a named file's name back to the card.
 */
public class PunchCardArchiveScreen extends AbstractContainerScreen<HeldCardMenu> {
    private static final int ROWS = 6, ROW_H = 12;
    private final Path dir = FMLPaths.GAMEDIR.get().resolve("punch_cards");
    private List<String> files = List.of();
    private int selected = -1, scroll;
    private Component status = Component.empty();
    private int statusColor = 0xFFFFFF;
    private EditBox name;
    private Button importButton, exportButton;

    public PunchCardArchiveScreen(HeldCardMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 170;
    }

    @Override
    protected void init() {
        super.init();
        name = new EditBox(font, leftPos + 8, topPos + 100, 100, 16, Component.translatable("gui.int16stone.drafting_table.name"));
        name.setMaxLength(48);
        addRenderableWidget(name);
        importButton = addRenderableWidget(Button.builder(Component.translatable("gui.int16stone.drafting_table.import"), b -> importFile())
                .bounds(leftPos + 8, topPos + 122, 76, 20).build());
        exportButton = addRenderableWidget(Button.builder(Component.translatable("gui.int16stone.drafting_table.export"), b -> exportCard())
                .bounds(leftPos + 92, topPos + 122, 76, 20).build());
        refresh();
    }

    private void refresh() {
        try {
            Files.createDirectories(dir);
            try (Stream<Path> s = Files.list(dir)) {
                files = s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".txt")).sorted().toList();
            }
        } catch (IOException e) {
            fail(String.valueOf(e.getMessage()));
        }
        selected = -1;
        scroll = 0;
    }

    private void fail(String why) {
        status = Component.translatable("gui.int16stone.drafting_table.error", why);
        statusColor = 0xFF5555;
    }

    private void ok(Component text) {
        status = text;
        statusColor = 0xFFFFFF;
    }

    private ItemStack held() {
        return minecraft.player.getMainHandItem();
    }

    private void importFile() {
        int max = Int16stoneConfig.maxCardSteps();
        Path file = dir.resolve(files.get(selected));
        try {
            // "-32768, " is the longest a signal gets, plus room for comments; anything bigger cannot fit on a card
            if (Files.size(file) > max * 8L + 65536) throw new IllegalArgumentException(Component.translatable("gui.int16stone.card_archive.too_big", max).getString());
            // a card takes the signals in order; a tape one step per line, a signal per channel
            String text = Files.readString(file, StandardCharsets.UTF_8);
            int width = PunchCardItem.width(held());
            short[] values = width == 1 ? PunchCard.parse(text, max) : PunchCard.parseTape(text, max / width);
            long wait = com.int16stone.Uploads.hold(values.length * 2L);
            if (wait > 0) throw new IllegalArgumentException(com.int16stone.Uploads.waitMessage(wait).getString());
            PacketDistributor.sendToServer(new CardUploadPayload(CardSignals.of(values), java.util.Optional.ofNullable(PunchCard.name(text)).map(n -> n.length() > PunchCardItem.MAX_NAME ? n.substring(0, PunchCardItem.MAX_NAME) : n)));
            ok(Component.translatable("gui.int16stone.card_archive.imported", values.length / width));
        } catch (IOException | RuntimeException e) {
            fail(String.valueOf(e.getMessage()));
        }
    }

    private void exportCard() {
        String base = (name.getValue().isBlank() ? PunchCardItem.name(held()) : name.getValue()).replaceAll("[^A-Za-z0-9_-]", "");
        if (base.isEmpty()) base = "card";
        String file = base + ".txt";
        for (int i = 2; Files.exists(dir.resolve(file)); i++) file = base + "_" + i + ".txt";
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(file), PunchCard.format(PunchCardItem.signals(held()).values(), PunchCardItem.name(held())), StandardCharsets.UTF_8);
            refresh();
            ok(Component.translatable("gui.int16stone.drafting_table.exported", file));
        } catch (IOException | RuntimeException e) {
            fail(String.valueOf(e.getMessage()));
        }
    }

    @Override
    protected void containerTick() {
        boolean card = held().getItem() instanceof PunchCardItem;
        importButton.active = selected >= 0 && card;
        exportButton.active = card && held().has(com.int16stone.Int16stone.CARD_SIGNALS.get());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = leftPos + 8, y = topPos + 20;
        if (mx >= x && mx < x + 160 && my >= y && my < y + ROWS * ROW_H) {
            int i = scroll + (int) (my - y) / ROW_H;
            if (i < files.size()) selected = i;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, Math.min(files.size() - ROWS, scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256) return super.keyPressed(key, scan, mods);
        return name.keyPressed(key, scan, mods) || name.canConsumeInput() || super.keyPressed(key, scan, mods);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF222222);
        g.fill(leftPos + 8, topPos + 20, leftPos + 168, topPos + 20 + ROWS * ROW_H, 0xFF000000);
        if (files.isEmpty()) g.drawWordWrap(font, Component.translatable("gui.int16stone.card_archive.empty"), leftPos + 12, topPos + 24, 152, 0x888888);
        for (int r = 0; r < ROWS && scroll + r < files.size(); r++) {
            int y = topPos + 20 + r * ROW_H;
            if (scroll + r == selected) g.fill(leftPos + 8, y, leftPos + 168, y + ROW_H, 0xFF555555);
            g.drawString(font, font.plainSubstrByWidth(files.get(scroll + r), 152), leftPos + 12, y + 2, 0xFFFFFF, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        g.drawWordWrap(font, status, 8, 146, imageWidth - 16, statusColor);
    }
}
