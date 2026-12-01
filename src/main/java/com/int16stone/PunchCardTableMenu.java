package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

/** Slotless menu of the Punch Card Table; it only holds the position. Uploads arrive as a {@link PunchCardUploadPayload}. */
public class PunchCardTableMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    private final ContainerLevelAccess access;

    public PunchCardTableMenu(int id, ContainerLevelAccess access, BlockPos pos) {
        super(Int16stone.PUNCH_CARD_TABLE_MENU.get(), id);
        this.access = access;
        this.pos = pos;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Int16stone.PUNCH_CARD_TABLE.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
