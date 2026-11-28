package com.aerostone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class SignalTransmitterBlockEntity extends BlockEntity implements MenuProvider {
    private int signal;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return signal;
        }

        @Override
        public void set(int index, int value) {
            signal = value;
            setChanged();
        }

        @Override
        public int getCount() {
            return 1;
        }
    };

    public SignalTransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(Aerostone.SIGNAL_TRANSMITTER_BE.get(), pos, state);
    }

    public int signal() {
        return signal;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("signal", signal);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        signal = tag.getInt("signal");
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SignalMenu(id, data, ContainerLevelAccess.create(level, worldPosition));
    }
}
