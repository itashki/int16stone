package com.aerostone;

import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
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
    private int signal;

    public ConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(Aerostone.CONNECTOR_BE.get(), pos, state);
    }

    public UUID uuid() {
        return uuid;
    }

    public int signal() {
        return signal;
    }

    public ConnectorType type() {
        return ((ConnectorBlock) getBlockState().getBlock()).type();
    }

    /** Whether this end takes a new wire to {@code other}; a wire needs both ends to accept it. */
    public boolean accepts(ConnectorBlockEntity other, boolean multi) {
        return type().accepts(other.type(), links.size(), multi);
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
        // shortcut: every connector searches its whole network every tick; share one search per network if big builds lag
        int s = SignalNetwork.maxSignal(worldPosition, p -> wires(level, p), p -> source(level, p));
        if (s != signal) {
            signal = s;
            changed();
            // lets the block this sits on, such as a decoder, re-read it now
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    /** Cuts every wire on this connector and drops one coil per wire. */
    public void cutWires() {
        if (links.isEmpty()) return;
        for (UUID other : links) {
            ConnectorBlockEntity o = find(level, other);
            if (o != null) o.unlink(uuid);
        }
        // shortcut: a far end that is not loaded keeps a dead link and drops one extra coil if broken later; rare with 16-block wires
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                new ItemStack(Aerostone.WIRE_COIL.get(), links.size()));
        links.clear();
        changed();
    }

    private BlockPos base() {
        return worldPosition.relative(getBlockState().getValue(ConnectorBlock.FACING).getOpposite());
    }

    private static int source(Level level, BlockPos pos) {
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof ConnectorBlockEntity be)) return 0;
        BlockPos base = be.base();
        return be.type() == ConnectorType.DISPATCHER && level.isLoaded(base)
                && level.getBlockEntity(base) instanceof SignalEmitterBlockEntity e ? e.signal() : 0;
    }

    // shortcut: unloaded parts of a network are skipped, fine while wires are short
    private static List<SignalNetwork.Wire<BlockPos>> wires(Level level, BlockPos pos) {
        List<SignalNetwork.Wire<BlockPos>> out = new ArrayList<>();
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof ConnectorBlockEntity be)) return out;
        for (UUID id : be.links) {
            ConnectorBlockEntity far = find(level, id);
            if (far != null) out.add(new SignalNetwork.Wire<>(far.getBlockPos(), 0));
        }
        BlockPos base = be.base();
        // the relay hop goes one way; those receivers don't reach back
        if (be.type() == ConnectorType.DISPATCHER && level.isLoaded(base)
                && (level.getBlockState(base).is(Aerostone.SIGNAL_RELAY.get())
                        || level.getBlockState(base).is(Aerostone.SIGNAL_READER_RELAY.get()))) {
            for (ConnectorBlockEntity r : receiversOn(level, base)) {
                out.add(new SignalNetwork.Wire<>(r.getBlockPos(), SignalNetwork.ANY));
            }
        }
        return out;
    }

    private static List<ConnectorBlockEntity> receiversOn(Level level, BlockPos base) {
        List<ConnectorBlockEntity> out = new ArrayList<>();
        for (Direction d : Direction.values()) {
            BlockPos c = base.relative(d);
            if (level.isLoaded(c) && level.getBlockEntity(c) instanceof ConnectorBlockEntity be
                    && be.type() == ConnectorType.RECEIVER && be.getBlockState().getValue(ConnectorBlock.FACING) == d) {
                out.add(be);
            }
        }
        return out;
    }

    /** The highest signal the receiver connectors on {@code base} hold: what a reader relay shows and a decoder turns into redstone. */
    public static int read(Level level, BlockPos base) {
        return receiversOn(level, base).stream().mapToInt(ConnectorBlockEntity::signal).max().orElse(0);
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
        tag.putInt("signal", signal);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        links.clear();
        signal = Mth.clamp(tag.getInt("signal"), 0, SignalNetwork.MAX_SIGNAL);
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
