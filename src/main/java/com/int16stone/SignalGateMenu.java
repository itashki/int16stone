package com.int16stone;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

/**
 * Slotless gate menu. Data slots: 0..2 the port channels (-1..15; inputs, then the output), 3 length, 4 period, 5 strength.
 * Button ids: {@code port * 17 + channel + 1} (below {@link #TIMER_BASE}), or {@code TIMER_BASE + field * 32768 + value}.
 */
public class SignalGateMenu extends AbstractContainerMenu {
    public static final int SLOTS = 6, TIMER_BASE = 64, TIMER_RANGE = Short.MAX_VALUE + 1;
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
        if (op != GateOp.TIMER || field > 2) return false;
        data.set(3 + field, (id - TIMER_BASE) % TIMER_RANGE);
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Int16stone.GATES.get(op.ordinal()).get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
