package com.int16stone;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** Slotless menu; the value syncs as container data and is set from the client via the button id. */
public class SignalMenu extends AbstractContainerMenu {
    private final ContainerData data;
    private final ContainerLevelAccess access;

    public SignalMenu(int id, Inventory inv) {
        this(id, new SimpleContainerData(1), ContainerLevelAccess.NULL);
    }

    public SignalMenu(int id, ContainerData data, ContainerLevelAccess access) {
        super(Int16stone.SIGNAL_MENU.get(), id);
        this.data = data;
        this.access = access;
        addDataSlots(data);
    }

    public int signal() {
        return data.get(0);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id < SignalNetwork.MIN_SIGNAL || id > SignalNetwork.MAX_SIGNAL) return false;
        data.set(0, id);
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof SignalEmitterBlockEntity
                && player.canInteractWithBlock(pos, 4), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
