package com.int16stone;

import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Intersectiond;
import org.joml.Vector3d;

/**
 * One place where wires attach: its identity, its wires and, for a receiver, the signals it reads.
 * A connector hosts one end; a plate hosts one per built-in post.
 */
public final class WireEnd {
    /** A network node: the block an end sits on and the end's index there. */
    public record Node(BlockPos pos, int port) {
        // BlockPos's own hash collides badly across a flat wall of blocks (x + 31 y repeats), which turns the network
        // caches' hash maps into trees on a big build; mix the packed position instead
        @Override
        public int hashCode() {
            return it.unimi.dsi.fastutil.HashCommon.long2int(it.unimi.dsi.fastutil.HashCommon.mix(pos.asLong())) * 31 + port;
        }
    }

    /** Where a wire's far end is, seen from this end: the block offset and the far end's index. */
    public record Far(BlockPos off, int port) {}

    /** The block entity an end sits on; it gives the end its place and its role. */
    public interface Host {
        List<WireEnd> ends();

        /** Where the end's wires attach, in block coordinates (0-1). A pure function of the block state and the end's index, so both sides agree. */
        Vec3 anchor(WireEnd end);

        /** A big end joins big wires and never reads or emits. */
        default boolean big(WireEnd end) {
            return false;
        }

        /** Only a receiver searches its network and stores signals. */
        boolean receiver(WireEnd end);

        /** Writes what the end emits per channel into {@code out}, which arrives all NONE. */
        void sources(WireEnd end, int[] out);

        /** A receiver's signals changed; with {@code notify} whatever reads them must re-read now. */
        void signalsChanged(WireEnd end, boolean notify);

        default BlockEntity entity() {
            return (BlockEntity) this;
        }

        /** The end a click at {@code local} (block coordinates) means: the nearest one. */
        default WireEnd endAt(Vec3 local) {
            WireEnd best = null;
            for (WireEnd e : ends()) {
                if (best == null || anchor(e).distanceToSqr(local) < anchor(best).distanceToSqr(local)) best = e;
            }
            return best;
        }
    }

    public final Host host;
    public final int port;
    private UUID uuid = UUID.randomUUID();
    // far end's id -> the wire's channel: a dye colour id, SignalNetwork.MULTI or SignalNetwork.BIG
    private final Map<UUID, Integer> links = new HashMap<>();
    // the far end's place, saved with the link so a schematic can rebuild the wire without UUIDs
    private final Map<UUID, Far> farPlace = new HashMap<>();
    // wires left open by a printed schematic: the far end's place -> channel, resolved once that end is placed
    private final Map<Far, Integer> pending = new HashMap<>();
    // far ends of big links whose reel sits at this end
    private final Set<UUID> reels = new HashSet<>();
    private int[] signals = noSignals();

    public WireEnd(Host host, int port) {
        this.host = host;
        this.port = port;
    }

    /** {@code count} ends for one host, indexed from 0. */
    public static List<WireEnd> create(Host host, int count) {
        List<WireEnd> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(new WireEnd(host, i));
        return List.copyOf(out);
    }

    private Level level() {
        return host.entity().getLevel();
    }

    public BlockPos pos() {
        return host.entity().getBlockPos();
    }

    public Node node() {
        return new Node(pos(), port);
    }

    private boolean removed() {
        return host.entity().isRemoved();
    }

    /** Where the wires attach, in the coordinates of the level that holds the block (a sub-level's plot when on one). */
    public Vec3 local() {
        return Vec3.atLowerCornerOf(pos()).add(host.anchor(this));
    }

    /** Where the wires attach, in world space: a sub-level's blocks live far away in its plot. */
    public Vec3 point() {
        return SableCompanion.INSTANCE.projectOutOfSubLevel(level(), local());
    }

    public UUID uuid() {
        return uuid;
    }

    static int[] noSignals() {
        int[] a = new int[SignalNetwork.CHANNELS];
        Arrays.fill(a, SignalNetwork.NONE);
        return a;
    }

    public int[] signals() {
        return signals;
    }

    public boolean big() {
        return host.big(this);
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
        farPlace.remove(other);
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
        farPlace.remove(other);
        reels.remove(other);
        if (channel == null) return;
        changed();
        WireEnd o = find(level(), other);
        if (o != null) {
            o.unlink(uuid);
            o.level().getChunkAt(o.pos()).setUnsaved(true); // setChanged skips a chunk that is not fully loaded
        }
        // An unloaded far end keeps a dead link, so only the lower UUID drops: exactly one coil in either break order.
        if (o == null && uuid.compareTo(other) > 0) return;
        dropCoil(channel);
    }

    private void dropCoil(int channel) {
        BlockPos p = pos();
        Containers.dropItemStack(level(), p.getX(), p.getY(), p.getZ(), WireCoilItem.coil(channel));
    }

    private static int snapLength(int channel) {
        return channel == SignalNetwork.BIG ? WireCoilItem.BIG_SNAP_LENGTH : WireCoilItem.SNAP_LENGTH;
    }

    /** The longest link limit among this end's wires. */
    public int snapLength() {
        int max = WireCoilItem.SNAP_LENGTH;
        for (int channel : links.values()) max = Math.max(max, snapLength(channel));
        return max;
    }

    public record Hit(WireEnd end, UUID other) {
        public int channel() {
            return end.links.get(other);
        }
    }

    private static final double PICK_RADIUS = 0.25;
    private static final int PICK_SEGMENTS = 16;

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
        for (WireEnd end : level.getData(Int16stone.LOADED_CONNECTORS).all()) {
            Vec3 p = end.point();
            if (p.distanceTo(eye) > range + end.snapLength() || end.isShadow()) continue; // the cheap test first
            for (UUID id : end.links.keySet()) {
                // each wire once, from its lower-UUID end as the renderer does
                if (end.uuid.compareTo(id) >= 0) continue;
                WireEnd far = find(level, id);
                if (far == null) continue;
                Vec3 q = far.point();
                double len = p.distanceTo(q);
                Vec3 prev = p;
                for (int i = 1; i <= PICK_SEGMENTS; i++) {
                    double t = (double) i / PICK_SEGMENTS;
                    Vec3 next = p.lerp(q, t).subtract(0, WireCoilItem.sag(t, len, end.links.get(id)), 0);
                    double d = Intersectiond.findClosestPointsLineSegments(eye.x, eye.y, eye.z, rayEnd.x, rayEnd.y, rayEnd.z,
                            prev.x, prev.y, prev.z, next.x, next.y, next.z, onRay, onWire);
                    double along = onRay.distance(eye.x, eye.y, eye.z);
                    if (d < PICK_RADIUS * PICK_RADIUS && along < best) {
                        best = along;
                        hit = new Hit(end, id);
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
            WireEnd far = find(player.level(), hit.other());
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

    // What find gave for this end's wires, good until the level's index changes; a wire is looked up every tick and frame.
    private final Map<UUID, WireEnd> farMemo = new HashMap<>();
    private ConnectorIndex<WireEnd> farIndex;
    private int farVersion;

    /** {@link #find} for the far end of one of this end's wires. */
    public WireEnd far(UUID id) {
        ConnectorIndex<WireEnd> index = level().getData(Int16stone.LOADED_CONNECTORS);
        int version = index.version();
        if (index != farIndex || version != farVersion) {
            farMemo.clear();
            farIndex = index;
            farVersion = version;
        }
        WireEnd far = farMemo.get(id);
        if (far == null && !farMemo.containsKey(id)) {
            far = index.find(id, e -> !e.removed());
            farMemo.put(id, far);
        }
        return far;
    }

    /** The loaded end with this id, or null. */
    public static WireEnd find(Level level, UUID id) {
        return level.getData(Int16stone.LOADED_CONNECTORS).find(id, e -> !e.removed());
    }

    /** The end at {@code node}, or null. Reads the block entity through the level, which keeps a searched chunk ticketed (see docs/notes.md). */
    public static WireEnd at(Level level, Node node) {
        if (!level.isLoaded(node.pos()) || !(level.getBlockEntity(node.pos()) instanceof Host h)) return null;
        return node.port() >= 0 && node.port() < h.ends().size() ? h.ends().get(node.port()) : null;
    }

    /** The end a click on the block at {@code pos} means, or null when the block has none. */
    public static WireEnd aimed(Level level, BlockPos pos, Vec3 hit) {
        return level.getBlockEntity(pos) instanceof Host h ? h.endAt(hit.subtract(Vec3.atLowerCornerOf(pos))) : null;
    }

    /** An end whose UUID an earlier one owns: a copy, which acts as unlinked until it takes a fresh UUID. */
    public boolean isShadow() {
        Level level = level();
        if (level == null) return false;
        // the usual case, asked several times per end and tick: nothing in the level is a copy. Only for an end the
        // index holds: a fresh copy is loaded before it is listed, and until then the original owns its UUID
        if (listed && !removed() && !level.getData(Int16stone.LOADED_CONNECTORS).anyShared()) return false;
        return find(level, uuid) != this;
    }

    private boolean listed; // in the level's index, between onLoad and onRemoved
    private static final int SHADOW_TICKS = 20;
    // Transient: ticks this end has been a shadow.
    private int shadowTicks;

    /** Counts each shadow's ticks and turns one that lasted {@link #SHADOW_TICKS} into an independent copy. */
    public static void tickShadows(Level level) {
        ConnectorIndex<WireEnd> index = level.getData(Int16stone.LOADED_CONNECTORS);
        if (!index.shadowPassDue()) return;
        Set<WireEnd> shadows = new HashSet<>(index.shadows(e -> !e.removed()));
        for (WireEnd e : index.all()) {
            if (!shadows.contains(e)) e.shadowTicks = 0;
            else if (++e.shadowTicks >= SHADOW_TICKS) e.becomeCopy();
        }
    }

    // Its links turn into open wires by offset, so copied pairs re-link among themselves; the far ends and coils are untouched.
    private void becomeCopy() {
        invalidate();
        links.forEach((id, channel) -> {
            Far far = farPlace.get(id);
            if (far != null) pending.put(far, channel);
        });
        links.clear();
        farPlace.clear();
        reels.clear();
        shadowTicks = 0;
        rekey(UUID.randomUUID());
        changed();
    }

    private void rekey(UUID id) {
        boolean indexed = level() != null && level().getData(Int16stone.LOADED_CONNECTORS).remove(uuid, this);
        uuid = id;
        if (indexed) level().getData(Int16stone.LOADED_CONNECTORS).add(uuid, this);
    }

    /** The host's {@code onLoad}: NeoForge calls that on both sides once the block entity is in the level; a second entry for a UUID is a shadow. */
    public void onLoad() {
        invalidate();
        level().getData(Int16stone.LOADED_CONNECTORS).add(uuid, this);
        listed = true;
    }

    /** The host's {@code setRemoved}. Only its own entry, so an old copy going away can't evict the entry that owns the UUID. */
    public void onRemoved() {
        invalidate();
        listed = false;
        if (level() != null) level().getData(Int16stone.LOADED_CONNECTORS).remove(uuid, this);
    }

    // Both ends run this, and whichever ticks first snaps the wire for both, so exactly one coil drops.
    // A drop at a plot position is fine because Sable moves entities spawned in a plot out to the world.
    public void serverTick() {
        if (isShadow()) return;
        if (settled == changes) { // nothing to resolve, measure or cut: see below
            refresh(true);
            return;
        }
        int before = changes;
        boolean still = pending.isEmpty() && !inPlot();
        resolvePending();
        double reelSum = 0;
        int reelCount = 0;
        for (UUID other : List.copyOf(links.keySet())) {
            WireEnd o = far(other);
            if (o == null) continue; // far end not loaded: nothing to measure
            still &= !o.inPlot();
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
            double d2 = point().distanceToSqr(o.point());
            if (d2 > snapLength(links.get(other)) * snapLength(links.get(other))) {
                cut(other);
            } else if (reels.contains(other)) {
                reelSum += Math.sqrt(d2);
                reelCount++;
            }
        }
        reelSound(reelSum, reelCount);
        if (still && reels.isEmpty() && pending.isEmpty() && changes == before) settled = changes;
        // only a receiver's value is read, by the block it sits on
        refresh(true);
    }

    // Counts every change to any end's wires, and every end loaded or removed (all of them call invalidate).
    private static int changes;
    // The value of `changes` when this end last went through all its wires and found nothing to do and nothing that can
    // move: no open wire, no reel, and no end of its wires on a sub-level, so every length is what it was. Until
    // something changes the wires need no second look, which on a wall of lamps is most of a tick.
    private int settled = -1;
    private Boolean inPlot; // a block never leaves its place, so this is asked once

    private boolean inPlot() {
        if (inPlot == null) inPlot = SableCompanion.INSTANCE.isInPlotGrid(host.entity());
        return inPlot;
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
        Vec3 p = point();
        level().playSound(null, p.x, p.y, p.z, SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.BLOCKS, 1, pitch);
    }

    /** Recomputes a receiver's signals; on a change the host hears of it, with {@code notify} when its readers must re-read. */
    public void refresh(boolean notify) {
        if (!host.receiver(this) || isShadow()) return;
        int[] s = networkSignals();
        if (Arrays.equals(s, signals)) return;
        signals = s;
        host.signalsChanged(this, notify);
    }

    /** Every receiver reachable from {@code start} over any wire recomputes now and notifies its host on a change. */
    public static void propagate(Level level, Node start) {
        forget(level, start);
        Set<Node> seen = new HashSet<>(List.of(start));
        ArrayDeque<Node> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            Node p = queue.poll();
            WireEnd end = at(level, p);
            if (end != null) end.refresh(true);
            for (SignalNetwork.Wire<Node> w : cache(level).wires(p)) if (seen.add(w.to())) queue.add(w.to());
        }
    }

    private final SignalNetwork.Cache.Ref<Node> ref = new SignalNetwork.Cache.Ref<>();

    /** Per channel, the biggest source reachable from this end over wires. */
    public int[] networkSignals() {
        return cache(level()).signals(node(), true, ref); // never read back what this end emits
    }

    /** Per channel, the biggest source on the network including this end's own: what a reader shows for a picked end. */
    public int[] wireSignals() {
        return cache(level()).signals(node(), false);
    }

    // One cache per level. It keeps the wires until a link or an end changes (invalidate), and each game tick reads every
    // source again; that read touches every end's block once per tick, which keeps its chunk ticketed.
    private static final class Memo {
        long time;
        final SignalNetwork.Cache<Node> cache;

        Memo(long time, SignalNetwork.Cache<Node> cache) {
            this.time = time;
            this.cache = cache;
        }
    }

    private static final Map<Level, Memo> MEMOS = Collections.synchronizedMap(new WeakHashMap<>());

    private static SignalNetwork.Cache<Node> cache(Level level) {
        Memo m = MEMOS.get(level);
        long now = level.getGameTime();
        if (m == null) {
            // a weak map frees a key only if its value does not hold it, so the cache reaches its level through a weak reference;
            // otherwise every world left on the client stays in memory
            java.lang.ref.WeakReference<Level> ref = new java.lang.ref.WeakReference<>(level);
            m = new Memo(now, new SignalNetwork.Cache<>(n -> wires(ref.get(), n), n -> sources(ref.get(), n)));
            MEMOS.put(level, m);
        } else if (m.time != now) {
            m.time = now;
            m.cache.nextTick();
        }
        return m.cache;
    }

    /** Drops the level's memo: a link or an end's role changed. */
    public static void invalidate(Level level) {
        if (!level.isClientSide) changes++; // a client's updates are no reason for the server's ends to look again
        MEMOS.remove(level);
    }

    /** The end at {@code node} emits a new value: only its own networks search again, not every network in the level. */
    public static void forget(Level level, Node node) {
        Memo m = MEMOS.get(level);
        if (m != null && m.time == level.getGameTime()) m.cache.forget(node);
    }

    private void invalidate() {
        if (level() != null) invalidate(level());
    }

    /** Cuts every wire on this end: one coil per wire, in that wire's colour. */
    public boolean cutWires() {
        if (isShadow()) return false; // a copy must not cut the original's wires
        boolean any = !links.isEmpty();
        for (UUID other : List.copyOf(links.keySet())) cut(other);
        return any;
    }

    /** What the end at {@code node} emits on each channel (NONE where nothing): one lookup of its host for all 16 channels. */
    private static int[] sources(Level level, Node node) {
        int[] out = noSignals();
        WireEnd end = at(level, node);
        if (end != null && !end.big()) end.host.sources(end, out);
        return out;
    }

    // shortcut: unloaded parts of a network are skipped, fine while wires are short
    private static List<SignalNetwork.Wire<Node>> wires(Level level, Node node) {
        List<SignalNetwork.Wire<Node>> out = new ArrayList<>();
        WireEnd end = at(level, node);
        if (end == null || end.isShadow()) return out;
        for (Map.Entry<UUID, Integer> link : end.links.entrySet()) {
            WireEnd far = end.far(link.getKey());
            if (far != null) out.add(new SignalNetwork.Wire<>(far.node(), link.getValue()));
        }
        // two Signal Contacts whose pads meet are joined as if by an all-channel wire
        // and a contact's own pins are one relay
        if (end.host instanceof SignalContactBlockEntity c) {
            for (int p = 0; p < ContactPairing.PORTS; p++) {
                if (p != node.port()) out.add(new SignalNetwork.Wire<>(new Node(node.pos(), p), SignalNetwork.MULTI));
                if (c.partner() != null) out.add(new SignalNetwork.Wire<>(new Node(c.partner(), p), SignalNetwork.MULTI));
            }
        }
        return out;
    }

    /** A printed wire stays open until the end at its far place is there with the matching open wire; then both ends link. */
    private void resolvePending() {
        if (pending.isEmpty()) return;
        for (Map.Entry<Far, Integer> open : Map.copyOf(pending).entrySet()) {
            Far place = open.getKey();
            WireEnd far = at(level(), new Node(pos().offset(place.off()), place.port()));
            if (far == null || far == this) continue;
            Far back = new Far(place.off().multiply(-1), port);
            if (!open.getValue().equals(far.pending.get(back))) continue;
            pending.remove(place);
            far.pending.remove(back);
            int channel = open.getValue();
            double d2 = point().distanceToSqr(far.point());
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

    /** Moves the offsets of this end's wires with the schematic or contraption that carries it: a delta, so no pivot. */
    public void transformOffsets(UnaryOperator<BlockPos> move) {
        farPlace.replaceAll((id, far) -> new Far(move.apply(far.off()), far.port()));
        Map<Far, Integer> moved = new HashMap<>();
        pending.forEach((far, channel) -> moved.put(new Far(move.apply(far.off()), far.port()), channel));
        pending.clear();
        pending.putAll(moved);
    }

    private boolean pays(Far far) {
        return SignalNetwork.pays(far.off().getX(), far.off().getY(), far.off().getZ(), port, far.port());
    }

    /**
     * The wire coils a hand-built copy of these wires takes: one per wire, charged at one end of each pair (see {@link SignalNetwork#pays}).
     * A wire whose far end is outside the schematic is charged only at that end.
     */
    public List<ItemStack> wireCoils() {
        List<ItemStack> out = new ArrayList<>();
        farPlace.forEach((id, far) -> {
            Integer channel = links.get(id);
            if (channel != null && pays(far)) out.add(WireCoilItem.coil(channel));
        });
        pending.forEach((far, channel) -> {
            if (pays(far)) out.add(WireCoilItem.coil(channel));
        });
        return out;
    }

    /** What a schematic keeps of this end's wires: each open wire as a place and channel, never a UUID, so a copy has its own identity. */
    public void writeOpenWires(CompoundTag tag) {
        ListTag list = new ListTag();
        farPlace.forEach((id, far) -> {
            Integer channel = links.get(id);
            if (channel != null) list.add(openWire(far, channel));
        });
        pending.forEach((far, channel) -> list.add(openWire(far, channel)));
        tag.put("pending", list);
    }

    // "port" is the far end's index; left out for 0, which every plain connector is
    private static CompoundTag openWire(Far far, int channel) {
        CompoundTag t = new CompoundTag();
        t.putInt("x", far.off().getX());
        t.putInt("y", far.off().getY());
        t.putInt("z", far.off().getZ());
        t.putInt("channel", channel);
        if (far.port() != 0) t.putInt("port", far.port());
        return t;
    }

    private void changed() {
        BlockEntity be = host.entity();
        be.setChanged();
        BlockState state = be.getBlockState();
        if (level() != null) level().sendBlockUpdated(pos(), state, state, Block.UPDATE_CLIENTS);
    }

    /** Writes this end into {@code tag}: a connector's own tag, or one entry of a plate's "ports" list. */
    public void save(CompoundTag tag) {
        // not "id": chunk saving writes the block entity type into "id"
        tag.putUUID("uuid", uuid);
        ListTag list = new ListTag();
        links.forEach((id, channel) -> {
            if (level() != null && !isShadow()) { // a shadow's far ends belong to the original
                WireEnd far = find(level(), id);
                if (far != null) farPlace.put(id, new Far(far.pos().subtract(pos()), far.port));
            }
            CompoundTag t = new CompoundTag();
            t.putUUID("uuid", id);
            t.putInt("channel", channel);
            Far far = farPlace.get(id);
            if (far != null) {
                t.putIntArray("off", new int[] {far.off().getX(), far.off().getY(), far.off().getZ()});
                if (far.port() != 0) t.putInt("port", far.port());
            }
            if (reels.contains(id)) t.putBoolean("reel", true);
            list.add(t);
        });
        tag.put("links", list);
        ListTag open = new ListTag();
        pending.forEach((far, channel) -> open.add(openWire(far, channel)));
        tag.put("pending", open);
        tag.putIntArray("signals", signals);
    }

    public void load(CompoundTag tag) {
        invalidate();
        links.clear();
        farPlace.clear();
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
            if (off.length == 3) farPlace.put(id, new Far(new BlockPos(off[0], off[1], off[2]), c.getInt("port")));
            if (c.getBoolean("reel")) reels.add(id);
        }
        for (Tag t : tag.getList("pending", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            pending.put(new Far(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")), c.getInt("port")),
                    Mth.clamp(c.getInt("channel"), 0, SignalNetwork.BIG));
        }
        // the UUID can arrive after onLoad, from a client update packet or a mod that places the block and then loads its NBT
        if (tag.hasUUID("uuid") && !tag.getUUID("uuid").equals(uuid)) {
            rekey(tag.getUUID("uuid"));
        }
    }

    /** Saves a plate's ends as the list "ports", one entry per end in index order. */
    public static void saveAll(List<WireEnd> ends, CompoundTag tag) {
        ListTag list = new ListTag();
        for (WireEnd e : ends) {
            CompoundTag t = new CompoundTag();
            e.save(t);
            list.add(t);
        }
        tag.put("ports", list);
    }

    public static void loadAll(List<WireEnd> ends, CompoundTag tag) {
        ListTag list = tag.getList("ports", Tag.TAG_COMPOUND);
        for (int i = 0; i < ends.size(); i++) ends.get(i).load(i < list.size() ? list.getCompound(i) : new CompoundTag());
    }
}
