package com.aerostone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

/** Slotless Signal Circuit menu: it only holds the position; edits arrive as a {@link CircuitEditPayload}. */
public class SignalCircuitMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    private final ContainerLevelAccess access;

    public SignalCircuitMenu(int id, ContainerLevelAccess access, BlockPos pos) {
        super(Aerostone.SIGNAL_CIRCUIT_MENU.get(), id);
        this.access = access;
        this.pos = pos;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Aerostone.SIGNAL_CIRCUIT.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
