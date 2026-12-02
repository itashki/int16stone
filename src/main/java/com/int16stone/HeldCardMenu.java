package com.int16stone;

import java.util.function.Supplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * Slotless menu of a block that works on the Punch Card in the player's main hand: the Punch Card Table (editor) and
 * the Punch Card Archive (files). What they write arrives as a {@link CardUploadPayload}.
 */
public class HeldCardMenu extends AbstractContainerMenu {
    private final ContainerLevelAccess access;
    private final Supplier<? extends Block> block;

    public HeldCardMenu(MenuType<?> type, int id, ContainerLevelAccess access, Supplier<? extends Block> block) {
        super(type, id);
        this.access = access;
        this.block = block;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, block.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
