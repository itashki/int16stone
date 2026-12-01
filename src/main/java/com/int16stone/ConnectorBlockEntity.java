package com.int16stone;

import com.int16stone.aeronautics.SensorPedestalBlock;
import com.int16stone.aeronautics.SensorReadings;
import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Collections;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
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
    // the far end's offset from this connector, saved with the link so a schematic can rebuild the wire without UUIDs
    private final Map<UUID, BlockPos> farOffset = new HashMap<>();
    // wires left open by a printed schematic: offset to the far end -> channel, resolved once that end is placed
    private final Map<BlockPos, Integer> pending = new HashMap<>();
    // far ends of big links whose reel sits at this connector
    private final Set<UUID> reels = new HashSet<>();
    private int[] signals = noSignals();

    public ConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.CONNECTOR_BE.get(), pos, state);
    }

    public UUID uuid() {
        return uuid;
    }

    private static int[] noSignals() {
        int[] a = new int[SignalNetwork.CHANNELS];
        Arrays.fill(a, SignalNetwork.NONE);
        return a;
    }

    public int[] signals() {
        return signals;
    }

    public boolean big() {
        return ((ConnectorBlock) getBlockState().getBlock()).big;
    }

    /** Only a connector on a non-emitter block of this mod is a receiver; it alone searches and stores signals. */
    private boolean receiver() {
        BlockState b = level.getBlockState(base());
        if (big() || b.getBlock() instanceof SensorPedestalBlock) return false;
        // a gate's connectors: receivers on its input faces only; the output face is a source, the rest relays
        if (b.getBlock() instanceof SignalGateBlock g) {
            int port = SignalGateBlock.port(b, getBlockState().getValue(ConnectorBlock.FACING));
            return port >= 0 && port < g.op.inputs();
        }
        return !b.is(Int16stone.SIGNAL_EMITTER.get()) && !b.is(Int16stone.SIGNAL_GATE.get())
                && !b.is(Int16stone.REDSTONE_ENCODER.get()) && !b.is(Int16stone.BLOCK_ENCODER.get())
                && Int16stone.MODID.equals(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace());
    }

    public Map<UUID, Integer> links() {
        return links;
    }

    public void link(UUID other, int channel) {
        invalidate();
        if (!Integer.valueOf(channel).equals(links.put(other, channel))) changed();
    }

    public void unlink(UUID other) {
        invalidate();
        farOffset.remove(other);
        reels.remove(other);
        if (links.remove(other) != null) changed();
    }

    public void holdReel(UUID other) {
        if (reels.add(other)) changed();
    }

    public boolean holdsReel(UUID other) {
        return reels.contains(other);
    }

    public boolean holdsAnyReel() {
        return !reels.isEmpty();
    }

    /** Cuts the wire to {@code other} at both ends and drops its coil here. */
    public void cut(UUID other) {
        invalidate();
        Integer channel = links.remove(other);
        farOffset.remove(other);
        reels.remove(other);
        if (channel == null) return;
        changed();
        ConnectorBlockEntity o = find(level, other);
        if (o != null) {
            o.unlink(uuid);
            o.level.getChunkAt(o.worldPosition).setUnsaved(true); // setChanged skips a chunk that is not fully loaded
        }
        // An unloaded far end keeps a dead link, so only the lower UUID drops: exactly one coil in either break order.
        if (o == null && uuid.compareTo(other) > 0) return;
        dropCoil(channel);
    }

    private void dropCoil(int channel) {
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                WireCoilItem.coil(channel));
    }

    private static int snapLength(int channel) {
        return channel == SignalNetwork.BIG ? WireCoilItem.BIG_SNAP_LENGTH : WireCoilItem.SNAP_LENGTH;
    }

    /** The longest link limit among this connector's wires. */
    public int snapLength() {
        int max = WireCoilItem.SNAP_LENGTH;
        for (int channel : links.values()) max = Math.max(max, snapLength(channel));
        return max;
    }

    public record Hit(ConnectorBlockEntity end, UUID other) {
        public int channel() {
            return end.links.get(other);
        }
    }

    private static final double PICK_RADIUS = 0.25;
    private static final int PICK_SEGMENTS = 16;

    public static Vec3 world(Level level, BlockPos pos) {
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
        // shortcut: only wires with both ends loaded on the server can be picked; fine for wires up to 16 blocks long
        for (ConnectorBlockEntity be : level.getData(Int16stone.LOADED_CONNECTORS).all()) {
            if (be.isShadow()) continue;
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
                    Vec3 next = p.lerp(q, t).subtract(0, WireCoilItem.sag(t, len, be.links.get(id)), 0);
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
        boolean cutter = stack.is(Int16stone.WIRE_CUTTER.get());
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
            if (channel >= SignalNetwork.MULTI || channel == color) return;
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
        return level.getData(Int16stone.LOADED_CONNECTORS).find(id, be -> !be.isRemoved());
    }

    /** A connector whose UUID an earlier one owns: a copy, which acts as unlinked until it takes a fresh UUID. */
    private boolean isShadow() {
        return level != null && find(level, uuid) != this;
    }

    private static final int SHADOW_TICKS = 20;
    // Transient: ticks this connector has been a shadow.
    private int shadowTicks;

    /** Counts each shadow's ticks and turns one that lasted {@link #SHADOW_TICKS} into an independent copy. */
    public static void tickShadows(Level level) {
        ConnectorIndex<ConnectorBlockEntity> index = level.getData(Int16stone.LOADED_CONNECTORS);
        Set<ConnectorBlockEntity> shadows = new HashSet<>(index.shadows(be -> !be.isRemoved()));
        for (ConnectorBlockEntity be : index.all()) {
            if (!shadows.contains(be)) be.shadowTicks = 0;
            else if (++be.shadowTicks >= SHADOW_TICKS) be.becomeCopy();
        }
    }

    // Its links turn into open wires by offset, so copied pairs re-link among themselves; the far ends and coils are untouched.
    private void becomeCopy() {
        invalidate();
        links.forEach((id, channel) -> {
            BlockPos off = farOffset.get(id);
            if (off != null) pending.put(off, channel);
        });
        links.clear();
        farOffset.clear();
        reels.clear();
        shadowTicks = 0;
        rekey(UUID.randomUUID());
        changed();
    }

    private void rekey(UUID id) {
        boolean indexed = level != null && level.getData(Int16stone.LOADED_CONNECTORS).remove(uuid, this);
        uuid = id;
        if (indexed) level.getData(Int16stone.LOADED_CONNECTORS).add(uuid, this);
    }

    // NeoForge calls this on both sides once the block entity is in the level; a second entry for a UUID is a shadow.
    @Override
    public void onLoad() {
        super.onLoad();
        invalidate();
        level.getData(Int16stone.LOADED_CONNECTORS).add(uuid, this);
    }

    // Only its own entry, so an old copy going away can't evict the entry that owns the UUID.
    @Override
    public void setRemoved() {
        super.setRemoved();
        invalidate();
        if (level != null) level.getData(Int16stone.LOADED_CONNECTORS).remove(uuid, this);
    }

    // Both ends run this, and whichever ticks first snaps the wire for both, so exactly one coil drops.
    // A drop at a plot position is fine because Sable moves entities spawned in a plot out to the world.
    public void serverTick() {
        if (isShadow()) return;
        resolvePending();
        double reelSum = 0;
        int reelCount = 0;
        for (UUID other : List.copyOf(links.keySet())) {
            ConnectorBlockEntity o = find(level, other);
            if (o == null) continue; // far end not loaded: nothing to measure
            if (!o.links().containsKey(uuid)) {
                // the far end already dropped this wire, e.g. it broke while this end was being moved
                // the far end could not drop the coil if it cut while this end was absent: the lower UUID does
                Integer channel = links.get(other);
                unlink(other);
                if (uuid.compareTo(other) < 0) dropCoil(channel);
                continue;
            }
            // old saves and printed wires have no reel owner: the lower UUID takes it
            if (links.get(other) == SignalNetwork.BIG && !reels.contains(other) && !o.reels.contains(uuid)
                    && uuid.compareTo(other) < 0) holdReel(other);
            double d2 = world(level, worldPosition).distanceToSqr(world(level, o.getBlockPos()));
            if (d2 > snapLength(links.get(other)) * snapLength(links.get(other))) {
                cut(other);
            } else if (reels.contains(other)) {
                reelSum += Math.sqrt(d2);
                reelCount++;
            }
        }
        reelSound(reelSum, reelCount);
        // only a receiver's value is read, by the block it sits on
        refresh(true);
    }

    // Transient: the previous tick's total length of the reel wires, how many were measured, and ticks until the next sound.
    private double lastReelSum = Double.NaN;
    private int lastReelCount;
    private int reelCooldown;

    /** Plays the reeling sound when the measured reel wires got longer or shorter; a changed wire set only re-bases. */
    private void reelSound(double sum, int count) {
        if (reelCooldown > 0) reelCooldown--;
        float pitch = count == lastReelCount ? Reel.pitch(lastReelSum, sum) : 0;
        lastReelSum = count == 0 ? Double.NaN : sum;
        lastReelCount = count;
        if (pitch == 0 || reelCooldown > 0) return;
        reelCooldown = 4;
        Vec3 p = world(level, worldPosition);
        level.playSound(null, p.x, p.y, p.z, SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.BLOCKS, 1, pitch);
    }

    /** Recomputes a receiver's signals; on a change, tells the block it sits on (e.g. a decoder) to re-read them if {@code notify}. */
    private void refresh(boolean notify) {
        if (!receiver() || isShadow()) return;
        int[] s = networkSignals();
        if (Arrays.equals(s, signals)) return;
        signals = s;
        // only ReaderRenderer reads receiver signals on the client
        if (level.getBlockState(base()).getBlock() instanceof ReaderBlock) changed(); else setChanged();
        if (notify) level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    /** Silently refreshes the receiver on {@code face} of {@code base} and returns its signals, or null if there is none. */
    public static int[] refreshFace(Level level, BlockPos base, Direction face) {
        BlockPos c = base.relative(face);
        if (!level.isLoaded(c) || !(level.getBlockEntity(c) instanceof ConnectorBlockEntity be)
                || be.getBlockState().getValue(ConnectorBlock.FACING) != face || !be.receiver()) return null;
        be.refresh(false);
        return be.signals;
    }

    /** Every receiver reachable from {@code start} over any wire recomputes now and notifies its block on a change. */
    public static void propagate(Level level, BlockPos start) {
        forget(level, start);
        Set<BlockPos> seen = new HashSet<>(List.of(start));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            if (level.isLoaded(p) && level.getBlockEntity(p) instanceof ConnectorBlockEntity be) be.refresh(true);
            for (SignalNetwork.Wire<BlockPos> w : wires(level, p)) if (seen.add(w.to())) queue.add(w.to());
        }
    }

    /** Per channel, the biggest source reachable from this connector over wires. */
    public int[] networkSignals() {
        return cache(level).signals(worldPosition, true); // never read back what this face emits
    }

    /** Per channel, the biggest source on the network including this face's own: what a reader shows for a picked end. */
    public int[] wireSignals() {
        return cache(level).signals(worldPosition, false);
    }

    // One cache per level, valid for one game tick; the searches still touch every connector once per tick, which keeps its chunk ticketed.
    private record Memo(long time, SignalNetwork.Cache<BlockPos> cache) {}

    private static final Map<Level, Memo> MEMOS = Collections.synchronizedMap(new WeakHashMap<>());

    private static SignalNetwork.Cache<BlockPos> cache(Level level) {
        Memo m = MEMOS.get(level);
        if (m == null || m.time() != level.getGameTime()) {
            // a weak map frees a key only if its value does not hold it, so the cache reaches its level through a weak reference;
            // otherwise every world left on the client stays in memory
            java.lang.ref.WeakReference<Level> ref = new java.lang.ref.WeakReference<>(level);
            m = new Memo(level.getGameTime(), new SignalNetwork.Cache<>(p -> wires(ref.get(), p), p -> sources(ref.get(), p)));
            MEMOS.put(level, m);
        }
        return m.cache();
    }

    /** Drops the level's memo: a link or a connector's role changed. */
    public static void invalidate(Level level) {
        MEMOS.remove(level);
    }

    /** The connector at {@code pos} emits a new value: only its own networks search again, not every network in the level. */
    public static void forget(Level level, BlockPos pos) {
        Memo m = MEMOS.get(level);
        if (m != null && m.time() == level.getGameTime()) m.cache().forget(pos);
    }

    /** The block at {@code base} emits something new: the connectors on its faces are read again. */
    public static void sourceChanged(Level level, BlockPos base) {
        for (Direction d : Direction.values()) forget(level, base.relative(d));
    }

    private void invalidate() {
        if (level != null) invalidate(level);
    }

    /** Cuts every wire on this connector: one coil per wire, in that wire's colour. */
    public boolean cutWires() {
        if (isShadow()) return false; // a copy must not cut the original's wires
        boolean any = !links.isEmpty();
        for (UUID other : List.copyOf(links.keySet())) cut(other);
        return any;
    }

    private BlockPos base() {
        return worldPosition.relative(getBlockState().getValue(ConnectorBlock.FACING).getOpposite());
    }

    /** What the connector at {@code pos} emits on each channel (NONE where nothing): one lookup of its base block for all 16 channels. */
    private static int[] sources(Level level, BlockPos pos) {
        int[] out = noSignals();
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof ConnectorBlockEntity be) || be.big()) return out;
        BlockPos base = be.base();
        if (!level.isLoaded(base)) return out;
        Direction face = be.getBlockState().getValue(ConnectorBlock.FACING);
        BlockEntity on = level.getBlockEntity(base);
        if (on instanceof SignalEmitterBlockEntity e) Arrays.fill(out, e.signal());
        else if (on instanceof BlockEncoderBlockEntity e) Arrays.fill(out, e.signal());
        else if (on instanceof SignalCircuitBlockEntity c) for (int k = 0; k < out.length; k++) out[k] = c.outputOn(face, k);
        else if (on instanceof SignalGateBlockEntity g) {
            if (SignalGateBlock.port(g.getBlockState(), face) == g.op.inputs()) for (int k = 0; k < out.length; k++) out[k] = g.outputOn(k);
        } else {
            BlockState b = level.getBlockState(base);
            if (b.is(Int16stone.REDSTONE_ENCODER.get())) Arrays.fill(out, b.getValue(RedstoneEncoderBlock.POWER));
            else if (b.getBlock() instanceof SensorPedestalBlock) Arrays.fill(out, SensorReadings.read(level, base, face));
        }
        return out;
    }

    // shortcut: unloaded parts of a network are skipped, fine while wires are short
    private static List<SignalNetwork.Wire<BlockPos>> wires(Level level, BlockPos pos) {
        List<SignalNetwork.Wire<BlockPos>> out = new ArrayList<>();
        if (!level.isLoaded(pos)) return out;
        if (!(level.getBlockEntity(pos) instanceof ConnectorBlockEntity be) || be.isShadow()) return out;
        for (Map.Entry<UUID, Integer> link : be.links.entrySet()) {
            ConnectorBlockEntity far = find(level, link.getKey());
            if (far != null) out.add(new SignalNetwork.Wire<>(far.getBlockPos(), link.getValue()));
        }
        return out;
    }

    private static List<ConnectorBlockEntity> receiversOn(Level level, BlockPos base) {
        List<ConnectorBlockEntity> out = new ArrayList<>();
        for (Direction d : Direction.values()) {
            BlockPos c = base.relative(d);
            if (level.isLoaded(c) && level.getBlockEntity(c) instanceof ConnectorBlockEntity be
                    && be.receiver() && be.getBlockState().getValue(ConnectorBlock.FACING) == d) {
                out.add(be);
            }
        }
        return out;
    }

    /** Per channel, the biggest signal the receiver connectors on {@code base} hold: what a reader shows and a decoder turns into redstone. */
    public static int[] read(Level level, BlockPos base) {
        int[] out = noSignals();
        for (ConnectorBlockEntity r : receiversOn(level, base)) {
            for (int k = 0; k < out.length; k++) out[k] = Math.max(out[k], r.signals[k]);
        }
        return out;
    }

    /** A printed wire stays open until the connector at its far end is placed with the matching open wire; then both ends link. */
    private void resolvePending() {
        if (pending.isEmpty()) return;
        for (Map.Entry<BlockPos, Integer> open : Map.copyOf(pending).entrySet()) {
            BlockPos offset = open.getKey();
            BlockPos farPos = worldPosition.offset(offset);
            if (!level.isLoaded(farPos) || !(level.getBlockEntity(farPos) instanceof ConnectorBlockEntity far)) continue;
            BlockPos back = offset.multiply(-1);
            if (!open.getValue().equals(far.pending.get(back))) continue;
            pending.remove(offset);
            far.pending.remove(back);
            int channel = open.getValue();
            double d2 = world(level, worldPosition).distanceToSqr(world(level, far.worldPosition));
            int snap = snapLength(channel);
            // a hand-made wire could not exist: not yet linked, a big wire needs big ends, and within the snap length
            if (links.containsKey(far.uuid) || far.links.containsKey(uuid)
                    || channel == SignalNetwork.BIG && !(big() && far.big()) || d2 > snap * snap) {
                far.changed();
                changed();
                continue;
            }
            link(far.uuid, channel);
            far.link(uuid, channel);
            far.changed();
            changed();
        }
    }

    /** Moves the offsets of this connector's wires with the schematic or contraption that carries it: a delta, so no pivot. */
    public void transformOffsets(UnaryOperator<BlockPos> move) {
        farOffset.replaceAll((id, off) -> move.apply(off));
        Map<BlockPos, Integer> moved = new HashMap<>();
        pending.forEach((off, channel) -> moved.put(move.apply(off), channel));
        pending.clear();
        pending.putAll(moved);
    }

    /**
     * The wire coils a hand-built copy of these wires takes: one per wire, charged at the end whose offset is greater,
     * so a pair pays once. A wire whose far end is outside the schematic is charged only at that end.
     */
    public List<ItemStack> wireCoils() {
        List<ItemStack> out = new ArrayList<>();
        farOffset.forEach((id, off) -> {
            Integer channel = links.get(id);
            if (channel != null && off.compareTo(BlockPos.ZERO) > 0) out.add(WireCoilItem.coil(channel));
        });
        pending.forEach((off, channel) -> {
            if (off.compareTo(BlockPos.ZERO) > 0) out.add(WireCoilItem.coil(channel));
        });
        return out;
    }

    /** What a schematic keeps of this connector's wires: each open end as an offset and channel, never a UUID, so a copy has its own identity. */
    public void writeOpenWires(CompoundTag tag) {
        ListTag list = new ListTag();
        farOffset.forEach((id, off) -> {
            Integer channel = links.get(id);
            if (channel != null) list.add(openWire(off, channel));
        });
        pending.forEach((off, channel) -> list.add(openWire(off, channel)));
        tag.put("pending", list);
    }

    private static CompoundTag openWire(BlockPos off, int channel) {
        CompoundTag t = new CompoundTag();
        t.putInt("x", off.getX());
        t.putInt("y", off.getY());
        t.putInt("z", off.getZ());
        t.putInt("channel", channel);
        return t;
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
            if (level != null && !isShadow()) { // a shadow's far ends belong to the original
                ConnectorBlockEntity far = find(level, id);
                if (far != null) farOffset.put(id, far.worldPosition.subtract(worldPosition));
            }
            CompoundTag t = new CompoundTag();
            t.putUUID("uuid", id);
            t.putInt("channel", channel);
            BlockPos off = farOffset.get(id);
            if (off != null) t.putIntArray("off", new int[] {off.getX(), off.getY(), off.getZ()});
            if (reels.contains(id)) t.putBoolean("reel", true);
            list.add(t);
        });
        tag.put("links", list);
        ListTag open = new ListTag();
        pending.forEach((off, channel) -> open.add(openWire(off, channel)));
        tag.put("pending", open);
        tag.putIntArray("signals", signals);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        invalidate();
        links.clear();
        farOffset.clear();
        pending.clear();
        reels.clear();
        int[] loaded = tag.getIntArray("signals");
        signals = noSignals();
        if (loaded.length == signals.length) {
            for (int k = 0; k < loaded.length; k++) {
                if (loaded[k] != SignalNetwork.NONE) signals[k] = Mth.clamp(loaded[k], SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
            }
        }
        // clamped like the signal: a hand-edited or corrupt value must not index past the channels
        for (Tag t : tag.getList("links", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            UUID id = c.getUUID("uuid");
            links.put(id, Mth.clamp(c.getInt("channel"), 0, SignalNetwork.BIG));
            int[] off = c.getIntArray("off");
            if (off.length == 3) farOffset.put(id, new BlockPos(off[0], off[1], off[2]));
            if (c.getBoolean("reel")) reels.add(id);
        }
        for (Tag t : tag.getList("pending", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            pending.put(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")),
                    Mth.clamp(c.getInt("channel"), 0, SignalNetwork.BIG));
        }
        // the UUID can arrive after onLoad, from a client update packet or a mod that places the block and then loads its NBT
        if (tag.hasUUID("uuid") && !tag.getUUID("uuid").equals(uuid)) {
            rekey(tag.getUUID("uuid"));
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
