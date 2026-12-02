package com.int16stone;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

/**
 * Slotless gate menu. Data slots: 0..3 the port channels (-1..15; inputs, then the output), then one setting per input
 * port ({@link GateOp#defaults}; 0 for a port without one).
 * Button ids: {@code port * 17 + channel + 1} (below {@link #SETTING_BASE}), or {@link #settingButton}.
 */
public class SignalGateMenu extends AbstractContainerMenu {
    /** The most ports a gate has (three inputs and the output) and the most inputs. */
    public static final int PORTS = 4, INPUTS = 3, SLOTS = PORTS + INPUTS, SETTING_BASE = 128;
    /** Values are offset by VALUE_OFFSET so a negative one still encodes inside its field. */
    private static final int VALUE_OFFSET = 1 << 15, VALUE_RANGE = 1 << 16;

    /** Button id that sets the setting of input {@code port} to {@code value}, in SignalNetwork's int16 range. */
    public static int settingButton(int port, int value) {
        return SETTING_BASE + port * VALUE_RANGE + value + VALUE_OFFSET;
    }

    /** The setting of input {@code port}. */
    public int setting(int port) {
        return data.get(PORTS + port);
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
        if (id < SETTING_BASE) {
            int port = id / 17;
            if (port > op.inputs()) return false;
            data.set(port, id % 17 - 1);
            return true;
        }
        int port = (id - SETTING_BASE) / VALUE_RANGE;
        if (!op.hasSetting(port)) return false;
        data.set(PORTS + port, (id - SETTING_BASE) % VALUE_RANGE - VALUE_OFFSET);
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
