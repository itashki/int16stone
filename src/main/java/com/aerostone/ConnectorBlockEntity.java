package com.aerostone;

import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.HashSet;
import java.util.List;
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
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class ConnectorBlockEntity extends BlockEntity {
    private UUID uuid = UUID.randomUUID();
    private final Set<UUID> links = new HashSet<>();

    public ConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(Aerostone.CONNECTOR_BE.get(), pos, state);
    }

    public UUID uuid() {
        return uuid;
    }

    public ConnectorType type() {
        return ((ConnectorBlock) getBlockState().getBlock()).type();
    }

    /** Whether this end takes a new wire to {@code other}; a wire needs both ends to accept it. */
    public boolean accepts(ConnectorBlockEntity other) {
        // shortcut: a dispatcher whose chunk is not loaded isn't counted, so a relay could take a second one; rare with 16-block wires
        int dispatchers = (int) links.stream().map(id -> find(level, id))
                .filter(o -> o != null && o.type() == ConnectorType.DISPATCHER).count();
        return type().accepts(other.type(), links.size(), dispatchers);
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

    // Both ends run this, and whichever ticks first snaps the wire for both, so exactly one coil drops.
    // A drop at a plot position is fine because Sable moves entities spawned in a plot out to the world.
    public void serverTick() {
        for (UUID other : List.copyOf(links)) {
            ConnectorBlockEntity o = find(level, other);
            if (o == null) continue; // far end not loaded: nothing to measure
            if (!o.links().contains(uuid)) {
                // the far end already dropped this wire, e.g. it broke while this end was being moved
                unlink(other);
                continue;
            }
            if (SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, Vec3.atCenterOf(worldPosition),
                    Vec3.atCenterOf(o.getBlockPos())) > WireCoilItem.SNAP_LENGTH * WireCoilItem.SNAP_LENGTH) {
                unlink(other);
                o.unlink(uuid);
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                        new ItemStack(Aerostone.WIRE_COIL.get()));
            }
        }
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
