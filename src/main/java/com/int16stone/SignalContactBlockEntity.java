package com.int16stone;

import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A Signal Contact's five wire ends, one per pin ({@link ContactPairing#side}), all one plain relay ({@code WireEnd.wires}
 * joins them), plus its partner: the contact whose pad meets this one's
 * ({@link ContactPairing}). While paired, {@code WireEnd.wires} adds an all-channel wire between the two, so their networks
 * are one. The pairing is worked out once per server tick over every loaded contact of the level and is not saved; the
 * partner is synced to clients (the reader and the spark between pads that do not quite touch use it).
 */
public class SignalContactBlockEntity extends BlockEntity implements WireEnd.Host {
    /** How far a pin's tip is from the block's centre: 1 pixel inside its side, as art/Models.java contact() builds it. */
    private static final double TIP = 7 / 16.0;

    private final List<WireEnd> ends = WireEnd.create(this, ContactPairing.PORTS);
    private @Nullable BlockPos partner;

    public SignalContactBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.SIGNAL_CONTACT_BE.get(), pos, state);
    }

    /** The contact this one's pad meets (a block position in this level, maybe in a sub-level's plot), or null. */
    public @Nullable BlockPos partner() {
        return partner;
    }

    public Direction facing() {
        return getBlockState().getValue(SignalContactBlock.FACING);
    }

    /** The centre of the pad, in world space. */
    public Vec3 pad() {
        return project(0.5);
    }

    /** The point {@code out} blocks from the block's centre along the facing, in world space. */
    private Vec3 project(double out) {
        return SableCompanion.INSTANCE.projectOutOfSubLevel(level, local(out));
    }

    private Vec3 local(double out) {
        return Vec3.atCenterOf(worldPosition).add(Vec3.atLowerCornerOf(facing().getNormal()).scale(out));
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    @Override
    public Vec3 anchor(WireEnd end) {
        Direction side = Direction.from3DDataValue(ContactPairing.side(facing().get3DDataValue(), end.port));
        return new Vec3(0.5 + side.getStepX() * TIP, 0.5 + side.getStepY() * TIP, 0.5 + side.getStepZ() * TIP);
    }

    @Override
    public boolean receiver(WireEnd end) {
        return false;
    }

    @Override
    public void sources(WireEnd end, int[] out) {}

    @Override
    public void signalsChanged(WireEnd end, boolean notify) {}

    // ---- the loaded contacts of each level, on both sides -------------------------------------------------------
    private static final Map<Level, Set<SignalContactBlockEntity>> LOADED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Level, Long> PAIRED_AT = Collections.synchronizedMap(new WeakHashMap<>());

    /** Every loaded contact of {@code level}. */
    public static List<SignalContactBlockEntity> loaded(Level level) {
        Set<SignalContactBlockEntity> s = LOADED.get(level);
        return s == null ? List.of() : List.copyOf(s);
    }

    /**
     * Drops an unloading level's contacts. The weak keys alone never free a level: each contact in the value set holds
     * its level, and a client's block entities are not all removed when it leaves a world.
     */
    public static void forget(LevelAccessor level) {
        LOADED.remove(level);
        PAIRED_AT.remove(level);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        ends.forEach(WireEnd::onLoad);
        LOADED.computeIfAbsent(level, l -> new LinkedHashSet<>()).add(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ends.forEach(WireEnd::onRemoved);
        Set<SignalContactBlockEntity> s = LOADED.get(level);
        if (s != null) s.remove(this);
    }

    public void serverTick() {
        for (WireEnd e : ends) e.serverTick();
        long now = level.getGameTime();
        Long last = PAIRED_AT.get(level);
        if (last == null || last != now) {
            PAIRED_AT.put(level, now);
            pairAll(level);
        }
        // the state is saved but the partner is not: a contact that reloads lit, or is set over, takes the partner's word
        BlockState state = getBlockState();
        if (!isRemoved() && state.getValue(SignalContactBlock.CONNECTED) != (partner != null)) {
            level.setBlock(worldPosition, state.setValue(SignalContactBlock.CONNECTED, partner != null), 3);
        }
    }

    private static void pairAll(Level level) {
        List<SignalContactBlockEntity> loaded = loaded(level);
        List<SignalContactBlockEntity> all = new ArrayList<>(loaded.size());
        Map<BlockPos, Integer> index = new HashMap<>();
        for (SignalContactBlockEntity c : loaded) {
            if (c.isRemoved() || c.ends.get(0).isShadow()) {
                c.setPartner(null); // a contact that lost its slot (removed, shadow) drops its partner too
                continue;
            }
            index.put(c.worldPosition, all.size());
            all.add(c);
        }
        List<ContactPairing.Pad> pads = new ArrayList<>(all.size());
        int[] was = new int[all.size()];
        for (int i = 0; i < all.size(); i++) {
            SignalContactBlockEntity c = all.get(i);
            Vec3 inner = c.project(0), outer = c.project(1); // a sub-level moves rigidly, so the pad is halfway between
            Vec3 p = inner.add(outer).scale(0.5), n = outer.subtract(inner).normalize();
            pads.add(new ContactPairing.Pad(p.x, p.y, p.z, n.x, n.y, n.z));
            Integer j = c.partner == null ? null : index.get(c.partner);
            was[i] = j == null ? -1 : j;
        }
        int[] now = ContactPairing.pair(pads, was);
        for (int i = 0; i < all.size(); i++) all.get(i).setPartner(now[i] < 0 ? null : all.get(now[i]).worldPosition);
    }

    private void setPartner(@Nullable BlockPos p) {
        if (Objects.equals(p, partner)) return;
        boolean was = partner != null;
        partner = p;
        WireEnd.invalidate(level);
        if (isRemoved()) return;
        setChanged();
        BlockState state = getBlockState();
        BlockState next = state.setValue(SignalContactBlock.CONNECTED, p != null);
        if (next != state) level.setBlock(worldPosition, next, 3);
        level.sendBlockUpdated(worldPosition, next, next, 3);
        if (was != (p != null)) {
            Vec3 at = pad();
            level.playSound(null, at.x, at.y, at.z, p != null ? SoundEvents.COPPER_BULB_TURN_ON : SoundEvents.COPPER_BULB_TURN_OFF,
                    SoundSource.BLOCKS, 0.5f, p != null ? 1.4f : 1.1f);
        }
    }

    // ---- saving and sync: the partner travels only in the update tag ---------------------------------------------
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        WireEnd.saveAll(ends, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        WireEnd.loadAll(ends, tag);
        if (level != null && level.isClientSide) {
            BlockPos p = tag.contains("partner") ? NbtUtils.readBlockPos(tag, "partner").orElse(null) : null;
            if (!Objects.equals(p, partner)) {
                partner = p;
                WireEnd.invalidate(level);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        if (partner != null) tag.put("partner", NbtUtils.writeBlockPos(partner));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
