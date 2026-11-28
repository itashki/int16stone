package com.aerostone;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class ConnectorBlockEntity extends BlockEntity {
    private UUID uuid = UUID.randomUUID();
    private final Set<UUID> links = new HashSet<>();

    public ConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(Aerostone.CONNECTOR_BE.get(), pos, state);
    }

    public UUID uuid() {
        return uuid;
    }

    public Set<UUID> links() {
        return links;
    }

    public void link(UUID other) {
        if (links.add(other)) changed();
    }

    public void unlink(UUID other) {
        if (links.remove(other)) changed();
    }

    /** The loaded connector with this id, or null. */
    public static ConnectorBlockEntity find(Level level, UUID id) {
        ConnectorBlockEntity be = level.getData(Aerostone.LOADED_CONNECTORS).get(id);
        return be != null && !be.isRemoved() ? be : null;
    }

    // NeoForge calls this on both sides once the block entity is in the level; a moved copy overwrites the entry.
    @Override
    public void onLoad() {
        super.onLoad();
        level.getData(Aerostone.LOADED_CONNECTORS).put(uuid, this);
    }

    // Only its own entry, so an old copy going away can't evict its moved replacement.
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) level.getData(Aerostone.LOADED_CONNECTORS).remove(uuid, this);
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // not "id": chunk saving writes the block entity type into "id"
        tag.putUUID("uuid", uuid);
        ListTag list = new ListTag();
        links.forEach(l -> list.add(NbtUtils.createUUID(l)));
        tag.put("links", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        links.clear();
        for (Tag t : tag.getList("links", Tag.TAG_INT_ARRAY)) links.add(NbtUtils.loadUUID(t));
        // the UUID can arrive after onLoad, from a client update packet or a mod that places the block and then loads its NBT
        if (tag.hasUUID("uuid") && !tag.getUUID("uuid").equals(uuid)) {
            boolean indexed = level != null && level.getData(Aerostone.LOADED_CONNECTORS).remove(uuid, this);
            uuid = tag.getUUID("uuid");
            if (indexed) level.getData(Aerostone.LOADED_CONNECTORS).put(uuid, this);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
