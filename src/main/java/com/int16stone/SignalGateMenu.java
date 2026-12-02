package com.int16stone;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

/**
 * Slotless gate menu. Data slots: 0..2 the port channels (-1..15; inputs, then the output), 3 length, 4 period, 5 strength, 6 random min, 7 random max.
 * Button ids: {@code port * 17 + channel + 1} (below {@link #TIMER_BASE}), or {@link #timerButton}.
 */
public class SignalGateMenu extends AbstractContainerMenu {
    public static final int SLOTS = 8, TIMER_BASE = 64;
    /** Timer values are offset by VALUE_OFFSET so a negative strength still encodes inside its field. */
    private static final int VALUE_OFFSET = 1 << 15, TIMER_RANGE = 1 << 16;

    /** Button id that sets timer field (0 length, 1 period, 2 strength, 3 random min, 4 random max) to {@code value}, in SignalNetwork's int16 range. */
    public static int timerButton(int field, int value) {
        return TIMER_BASE + field * TIMER_RANGE + value + VALUE_OFFSET;
    }

    public final GateOp op;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    public SignalGateMenu(int id, ContainerData data, ContainerLevelAccess access, GateOp op) {
        super(Int16stone.SIGNAL_GATE_MENU.get(), id);
        this.op = op;
        this.data = data;
        this.access = access;
        addDataSlots(data);
    }

    public int slot(int i) {
        return data.get(i);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id < 0) return false;
        if (id < TIMER_BASE) {
            int port = id / 17;
            if (port > op.inputs()) return false;
            data.set(port, id % 17 - 1);
            return true;
        }
        int field = (id - TIMER_BASE) / TIMER_RANGE;
        if (op == GateOp.TIMER ? field > 2 : op != GateOp.RANDOM || field < 3 || field > 4) return false;
        data.set(3 + field, (id - TIMER_BASE) % TIMER_RANGE - VALUE_OFFSET);
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof SignalGateBlockEntity g && g.op == op
                && player.canInteractWithBlock(pos, 4), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
