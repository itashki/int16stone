package com.int16stone.client;

import com.int16stone.CircuitBlueprintItem;
import com.int16stone.Int16stone;
import com.int16stone.DraftingTableMenu;
import com.int16stone.BlueprintUploadPayload;
import com.int16stone.SignalCircuitBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Lists the `blueprints/*.nbt` files in the game folder; imports one onto the held blueprint or exports the held blueprint. */
public class DraftingTableScreen extends AbstractContainerScreen<DraftingTableMenu> {
    private static final int ROWS = 6, ROW_H = 12;
    private final Path dir = FMLPaths.GAMEDIR.get().resolve("blueprints");
    private final Path oldDir = FMLPaths.GAMEDIR.get().resolve("punchcards"); // the folder's name while blueprints were punch cards
    private List<String> files = List.of();
    private int selected = -1, scroll;
    private Component status = Component.empty();
    private int statusColor = 0xFFFFFF;
    private EditBox name;
    private Button importButton, exportButton;

    public DraftingTableScreen(DraftingTableMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 160;
    }

    @Override
    protected void init() {
        super.init();
        name = new EditBox(font, leftPos + 8, topPos + 100, 100, 16, Component.translatable("gui.int16stone.drafting_table.name"));
        name.setMaxLength(48);
        addRenderableWidget(name);
        importButton = addRenderableWidget(Button.builder(Component.translatable("gui.int16stone.drafting_table.import"), b -> importFile())
                .bounds(leftPos + 8, topPos + 122, 76, 20).build());
        exportButton = addRenderableWidget(Button.builder(Component.translatable("gui.int16stone.drafting_table.export"), b -> exportBlueprint())
                .bounds(leftPos + 92, topPos + 122, 76, 20).build());
        refresh();
    }

    private void refresh() {
        try {
            if (Files.isDirectory(oldDir) && !Files.exists(dir)) Files.move(oldDir, dir);
            Files.createDirectories(dir);
            try (Stream<Path> s = Files.list(dir)) {
                files = s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".nbt")).sorted().toList();
            }
        } catch (IOException e) {
            fail(e);
        }
        selected = -1;
        scroll = 0;
    }

    private void fail(Exception e) {
        status = Component.translatable("gui.int16stone.drafting_table.error", String.valueOf(e.getMessage()));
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
        try {
            CompoundTag tag = NbtIo.readCompressed(dir.resolve(files.get(selected)), NbtAccounter.create(2_000_000L));
            com.int16stone.Circuit circuit = SignalCircuitBlockEntity.read(tag);
            CompoundTag design = SignalCircuitBlockEntity.blueprint(circuit);
            if (!circuit.name.isEmpty()) design.putString("name", circuit.name); // the blueprint takes the file's name
            long wait = com.int16stone.Uploads.hold(com.int16stone.Uploads.wireBytes(design));
            if (wait > 0) throw new IllegalStateException(com.int16stone.Uploads.waitMessage(wait).getString());
            PacketDistributor.sendToServer(new BlueprintUploadPayload(design));
            ok(Component.translatable("gui.int16stone.drafting_table.imported"));
        } catch (IOException | RuntimeException e) {
            fail(e);
        }
    }

    private void exportBlueprint() {
        String base = (name.getValue().isBlank() ? com.int16stone.PunchCardItem.name(held()) : name.getValue()).replaceAll("[^A-Za-z0-9_-]", "");
        if (base.isEmpty()) base = "blueprint";
        String file = base + ".nbt";
        for (int i = 2; Files.exists(dir.resolve(file)); i++) file = base + "_" + i + ".nbt";
        try {
            Files.createDirectories(dir);
            CompoundTag design = held().get(Int16stone.CIRCUIT_DESIGN.get()).copy();
            String named = com.int16stone.PunchCardItem.name(held());
            if (!named.isBlank()) design.putString("name", named); // the blueprint's name goes with the file
            NbtIo.writeCompressed(design, dir.resolve(file));
            refresh();
            ok(Component.translatable("gui.int16stone.drafting_table.exported", file));
        } catch (IOException | RuntimeException e) {
            fail(e);
        }
    }

    @Override
    protected void containerTick() {
        ItemStack blueprint = held();
        boolean isBlueprint = blueprint.getItem() instanceof CircuitBlueprintItem;
        importButton.active = selected >= 0 && isBlueprint;
        exportButton.active = isBlueprint && blueprint.has(Int16stone.CIRCUIT_DESIGN.get());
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
        if (files.isEmpty()) g.drawWordWrap(font, Component.translatable("gui.int16stone.drafting_table.empty"), leftPos + 12, topPos + 24, 152, 0x888888);
        for (int r = 0; r < ROWS && scroll + r < files.size(); r++) {
            int y = topPos + 20 + r * ROW_H;
            if (scroll + r == selected) g.fill(leftPos + 8, y, leftPos + 168, y + ROW_H, 0xFF555555);
            g.drawString(font, font.plainSubstrByWidth(files.get(scroll + r), 152), leftPos + 12, y + 2, 0xFFFFFF, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        g.drawString(font, status, 8, 146, statusColor, false);
    }
}
