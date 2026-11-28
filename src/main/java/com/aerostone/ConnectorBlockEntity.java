package com.aerostone;

import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Intersectiond;
import org.joml.Vector3d;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public class ConnectorBlockEntity extends BlockEntity {
    private UUID uuid = UUID.randomUUID();
    // far connector's id -> the wire's channel: a dye colour id, or SignalNetwork.MULTI
    private final Map<UUID, Integer> links = new HashMap<>();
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
    public boolean accepts(ConnectorBlockEntity other, boolean multi, boolean big) {
        return type().accepts(other.type(), links.size(), multi, big);
    }

    public Map<UUID, Integer> links() {
        return links;
    }

    public void link(UUID other, int channel) {
        if (!Integer.valueOf(channel).equals(links.put(other, channel))) changed();
    }

    public void unlink(UUID other) {
        if (links.remove(other) != null) changed();
    }

    /** Cuts the wire to {@code other} at both ends and drops its coil here. */
    public void cut(UUID other) {
        Integer channel = links.remove(other);
        if (channel == null) return;
        changed();
        ConnectorBlockEntity o = find(level, other);
        if (o != null) o.unlink(uuid);
        // An unloaded far end keeps a dead link, so only the lower UUID drops: exactly one coil in either break order.
        if (o == null && uuid.compareTo(other) > 0) return;
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                type() == ConnectorType.BIG ? new ItemStack(Aerostone.BIG_WIRE_COIL.get()) : WireCoilItem.coil(channel));
    }

    public int snapLength() {
        return type() == ConnectorType.BIG ? WireCoilItem.BIG_SNAP_LENGTH : WireCoilItem.SNAP_LENGTH;
    }

    public record Hit(ConnectorBlockEntity end, UUID other) {}

    private static final double PICK_RADIUS = 0.25;
    private static final int PICK_SEGMENTS = 16;

    private static Vec3 world(Level level, BlockPos pos) {
        return SableCompanion.INSTANCE.projectOutOfSubLevel(level, Vec3.atCenterOf(pos));
    }

    /** The hanging wire the player looks at, within reach and in front of any block, or null. */
    public static Hit pick(Player player) {
        Level level = player.level();
        double range = player.blockInteractionRange();
        Vec3 eye = player.getEyePosition();
        Vec3 rayEnd = eye.add(player.getViewVector(1).scale(range));
        HitResult block = player.pick(range, 1, false);
        double best = block.getType() == HitResult.Type.BLOCK ? block.getLocation().distanceTo(eye) : range;
        Hit hit = null;
        Vector3d onRay = new Vector3d(), onWire = new Vector3d();
        // shortcut: only wires with both ends loaded on the server can be picked; fine for 16-block wires
        for (ConnectorBlockEntity be : List.copyOf(level.getData(Aerostone.LOADED_CONNECTORS).values())) {
            Vec3 p = world(level, be.worldPosition);
            if (p.distanceTo(eye) > range + be.snapLength()) continue;
            for (UUID id : be.links.keySet()) {
                // each wire once, from its lower-UUID end as the renderer does
                if (be.uuid.compareTo(id) >= 0) continue;
                ConnectorBlockEntity far = find(level, id);
                if (far == null) continue;
                Vec3 q = world(level, far.worldPosition);
                double len = p.distanceTo(q);
                Vec3 prev = p;
                for (int i = 1; i <= PICK_SEGMENTS; i++) {
                    double t = (double) i / PICK_SEGMENTS;
                    Vec3 next = p.lerp(q, t).subtract(0, WireCoilItem.sag(t, len), 0);
                    double d = Intersectiond.findClosestPointsLineSegments(eye.x, eye.y, eye.z, rayEnd.x, rayEnd.y, rayEnd.z,
                            prev.x, prev.y, prev.z, next.x, next.y, next.z, onRay, onWire);
                    double along = onRay.distance(eye.x, eye.y, eye.z);
                    if (d < PICK_RADIUS * PICK_RADIUS && along < best) {
                        best = along;
                        hit = new Hit(be, id);
                    }
                    prev = next;
                }
            }
        }
        return hit;
    }

    /** Aiming at a hanging wire: the Wire Cutter cuts just that wire and a dye recolours it; multi wires take no dye. */
    public static void useOnWire(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (player.level().isClientSide) return;
        boolean cutter = stack.is(Aerostone.WIRE_CUTTER.get());
        if (!cutter && !(stack.getItem() instanceof DyeItem)) return;
        Hit hit = pick(player);
        if (hit == null) return;
        if (cutter) {
            hit.end().cut(hit.other());
            player.level().playSound(null, player.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1, 1);
        } else {
            int color = ((DyeItem) stack.getItem()).getDyeColor().getId();
            ConnectorBlockEntity far = find(player.level(), hit.other());
            int channel = hit.end().links.get(hit.other());
            if (channel == SignalNetwork.MULTI || channel == color) return;
            hit.end().link(hit.other(), color);
            far.link(hit.end().uuid, color);
            stack.consume(1, player);
        }
        // vanilla fires this only after the block under the crosshair passes the click
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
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
        for (UUID other : List.copyOf(links.keySet())) {
            ConnectorBlockEntity o = find(level, other);
            if (o == null) continue; // far end not loaded: nothing to measure
            if (!o.links().containsKey(uuid)) {
                // the far end already dropped this wire, e.g. it broke while this end was being moved
                unlink(other);
                continue;
            }
            if (SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, Vec3.atCenterOf(worldPosition),
                    Vec3.atCenterOf(o.getBlockPos())) > snapLength() * snapLength()) {
                cut(other);
            }
        }
        // only a receiver's value is read, by the block it sits on
        if (type() != ConnectorType.RECEIVER) return;
        // shortcut: every receiver searches its whole network every tick; share one search per network if big builds lag
        int s = SignalNetwork.maxSignal(worldPosition, p -> wires(level, p), p -> source(level, p));
        if (s != signal) {
            signal = s;
            changed();
            // lets the block this sits on, such as a decoder, re-read it now
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    /** Cuts every wire on this connector: one coil per wire, in that wire's colour. */
    public boolean cutWires() {
        boolean any = !links.isEmpty();
        for (UUID other : List.copyOf(links.keySet())) cut(other);
        return any;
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
        if (!level.isLoaded(pos)) return out;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof WirePipeBlock pipe) {
            for (BlockPos to : pipe.links(state, level, pos)) {
                if (level.isLoaded(to)) out.add(new SignalNetwork.Wire<>(to, pipe.channel(state)));
            }
            return out;
        }
        if (!(level.getBlockEntity(pos) instanceof ConnectorBlockEntity be)) return out;
        for (Map.Entry<UUID, Integer> link : be.links.entrySet()) {
            ConnectorBlockEntity far = find(level, link.getKey());
            if (far != null) out.add(new SignalNetwork.Wire<>(far.getBlockPos(), link.getValue()));
        }
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (!level.isLoaded(n)) continue;
            BlockState ns = level.getBlockState(n);
            if (ns.getBlock() instanceof WirePipeBlock pipe && pipe.links(ns, level, n).contains(pos)) {
                out.add(new SignalNetwork.Wire<>(n, pipe.channel(ns)));
            }
        }
        BlockPos base = be.base();
        // the relay hop goes one way; those receivers don't reach back
        if ((be.type() == ConnectorType.DISPATCHER || be.type() == ConnectorType.BIG) && level.isLoaded(base)
                && (level.getBlockState(base).is(Aerostone.SIGNAL_RELAY.get())
                        || level.getBlockState(base).is(Aerostone.SIGNAL_READER_RELAY.get()))) {
            for (ConnectorBlockEntity r : receiversOn(level, base)) {
                if (r == be) continue; // a self-edge would merge every channel of its block wires
                // a channelled receiver takes the search's channel as is; otherwise its value is read on every channel
                out.add(new SignalNetwork.Wire<>(r.getBlockPos(), r.channelled(level) ? SignalNetwork.SAME : SignalNetwork.ANY));
            }
        }
        return out;
    }

    /** Whether a multi or big wire of its own, hanging or a joined block wire, reaches this connector; worked out from its own links, so no recursion through hops. */
    private boolean channelled(Level level) {
        if (type() == ConnectorType.BIG && !links.isEmpty() || links.containsValue(SignalNetwork.MULTI)) return true;
        for (Direction d : Direction.values()) {
            BlockPos n = worldPosition.relative(d);
            if (!level.isLoaded(n)) continue;
            BlockState ns = level.getBlockState(n);
            if (ns.getBlock() instanceof WirePipeBlock pipe && pipe.channel(ns) == SignalNetwork.MULTI
                    && pipe.links(ns, level, n).contains(worldPosition)) return true;
        }
        return false;
    }

    private static List<ConnectorBlockEntity> receiversOn(Level level, BlockPos base) {
        List<ConnectorBlockEntity> out = new ArrayList<>();
        for (Direction d : Direction.values()) {
            BlockPos c = base.relative(d);
            if (level.isLoaded(c) && level.getBlockEntity(c) instanceof ConnectorBlockEntity be
                    && (be.type() == ConnectorType.RECEIVER || be.type() == ConnectorType.BIG) && be.getBlockState().getValue(ConnectorBlock.FACING) == d) {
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
        links.forEach((id, channel) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("uuid", id);
            t.putInt("channel", channel);
            list.add(t);
        });
        tag.put("links", list);
        tag.putInt("signal", signal);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        links.clear();
        signal = Mth.clamp(tag.getInt("signal"), 0, SignalNetwork.MAX_SIGNAL);
        // clamped like the signal: a hand-edited or corrupt value must not index past the channels
        for (Tag t : tag.getList("links", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            links.put(c.getUUID("uuid"), Mth.clamp(c.getInt("channel"), 0, SignalNetwork.MULTI));
        }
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
