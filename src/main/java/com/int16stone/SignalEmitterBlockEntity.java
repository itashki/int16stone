package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class SignalEmitterBlockEntity extends BlockEntity implements MenuProvider {
    private int signal;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return signal;
        }

        @Override
        public void set(int index, int value) {
            signal = value;
            if (level != null) ConnectorBlockEntity.sourceChanged(level, worldPosition);
            setChanged();
            // clients read the signal too (the portable reader's table), so they need every change
            if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }

        @Override
        public int getCount() {
            return 1;
        }
    };

    public SignalEmitterBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.SIGNAL_EMITTER_BE.get(), pos, state);
    }

    public int signal() {
        return signal;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("signal", signal);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // NBT can come from an old world or /data, so keep it in range.
        signal = Mth.clamp(tag.getInt("signal"), SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
        if (level != null) ConnectorBlockEntity.invalidate(level);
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
