package com.int16stone;

import java.util.function.IntConsumer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The menu of a Punch Card Reader or Writer: the card slot, the player's inventory and the device's state.
 * Data slots (a slot syncs 16 bits, so big numbers take two): {@link #STATUS}, {@link #PERIOD}, {@link #LOOP},
 * then position, size and capacity as low and high halves.
 * Buttons: {@link #START}, {@link #STOP}, {@link #PAUSE}, {@link #RESUME}, {@link #LOOP_BUTTON}, or {@code PERIOD_BASE + period}.
 */
public class CardDeviceMenu extends AbstractContainerMenu {
    public static final int STATUS = 0, PERIOD = 1, LOOP = 2, POS = 3, SIZE = 5, MAX = 7, COUNT = 9;
    public static final int START = 0, STOP = 1, PAUSE = 2, RESUME = 3, LOOP_BUTTON = 4, PERIOD_BASE = 100;
    /** Reader status: stopped, playing, paused, finished. Writer status: paused, recording, held by its Pause pin, full. */
    public static final int IDLE = 0, RUNNING = 1, HELD = 2, DONE = 3;
    /** Where the card slot and the inventory are in the screen. */
    public static final int SLOT_X = 152, SLOT_Y = 20, INV_Y = 104;

    public final boolean reader;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final IntConsumer buttons;

    /** The client's menu. */
    public CardDeviceMenu(int id, Inventory inv, boolean reader) {
        this(id, inv, new SimpleContainer(1), new SimpleContainerData(COUNT), ContainerLevelAccess.NULL, reader, b -> {});
    }

    public CardDeviceMenu(int id, Inventory inv, Container card, ContainerData data, ContainerLevelAccess access, boolean reader, IntConsumer buttons) {
        super(Int16stone.CARD_DEVICE_MENU.get(), id);
        this.reader = reader;
        this.data = data;
        this.access = access;
        this.buttons = buttons;
        addSlot(new Slot(card, 0, SLOT_X, SLOT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof PunchCardItem;
            }

            @Override
            public boolean mayPickup(Player player) {
                return !locked();
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, 9 + r * 9 + c, 8 + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, INV_Y + 58));
        addDataSlots(data);
    }

    /** A recording writer keeps its card (also while its Pause pin holds it); pause it to take the card out. */
    public boolean locked() {
        return !reader && (status() == RUNNING || status() == HELD);
    }

    public int status() {
        return data.get(STATUS);
    }

    public int period() {
        return data.get(PERIOD);
    }

    public boolean loop() {
        return data.get(LOOP) != 0;
    }

    private int wide(int i) {
        return (data.get(i + 1) << 16) | (data.get(i) & 0xFFFF);
    }

    public int pos() {
        return wide(POS);
    }

    public int size() {
        return wide(SIZE);
    }

    public int max() {
        return wide(MAX);
    }

    /** Splits {@code v} over data slots {@code i} and {@code i + 1}, for {@link ContainerData#get}. */
    public static int half(int v, int which) {
        return which == 0 ? v & 0xFFFF : v >>> 16;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id < 0 || id > LOOP_BUTTON && (id < PERIOD_BASE + 1 || id > PERIOD_BASE + PunchCard.MAX_PERIOD)) return false;
        buttons.accept(id);
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof CardDeviceBlockEntity
                && player.canInteractWithBlock(pos, 4), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        if (index == 0) {
            if (!slot.mayPickup(player)) return ItemStack.EMPTY;
            ItemStack card = slot.remove(1); // through the device, so a writer bakes what it recorded first
            if (!moveItemStackTo(card, 1, slots.size(), true)) {
                slot.set(card);
            }
            return ItemStack.EMPTY;
        }
        if (!(stack.getItem() instanceof PunchCardItem) || slots.get(0).hasItem()) return ItemStack.EMPTY;
        slots.get(0).set(stack.split(1));
        slot.setChanged();
        return ItemStack.EMPTY; // one card per click
    }
}
