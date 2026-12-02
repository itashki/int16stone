package com.int16stone;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/**
 * Slotless lamp menu. Data slots, four each (red, green, blue, intensity): the pin channels (-1..15), the pin settings,
 * then what the pins read now (read-only).
 * Button ids: {@code pin * 17 + channel + 1} (below {@link #SETTING_BASE}), or {@link #settingButton}.
 */
public class SignalLampMenu extends AbstractContainerMenu {
    public static final int SLOTS = SignalLamp.PINS * 3, SETTING_BASE = 128;

    public static int settingButton(int pin, int value) {
        return SETTING_BASE + pin * 256 + value;
    }

    private final ContainerData data;
    private final ContainerLevelAccess access;

    public SignalLampMenu(int id, Inventory inv) {
        this(id, new SimpleContainerData(SLOTS), ContainerLevelAccess.NULL);
    }

    public SignalLampMenu(int id, ContainerData data, ContainerLevelAccess access) {
        super(Int16stone.SIGNAL_LAMP_MENU.get(), id);
        this.data = data;
        this.access = access;
        addDataSlots(data);
    }

    public int channel(int pin) {
        return data.get(pin);
    }

    public int setting(int pin) {
        return data.get(SignalLamp.PINS + pin);
    }

    public int value(int pin) {
        return data.get(2 * SignalLamp.PINS + pin);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id < 0) return false;
        if (id < SETTING_BASE) {
            int pin = id / 17;
            if (pin >= SignalLamp.PINS) return false;
            data.set(pin, id % 17 - 1);
            return true;
        }
        int pin = (id - SETTING_BASE) / 256;
        if (pin >= SignalLamp.PINS) return false;
        data.set(SignalLamp.PINS + pin, (id - SETTING_BASE) % 256);
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof SignalLampBlockEntity
                && player.canInteractWithBlock(pos, 4), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
