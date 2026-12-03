package com.int16stone;

import com.int16stone.aeronautics.SensorPedestalBlock;
import com.int16stone.aeronautics.SensorReadings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A connector's one wire end ({@link WireEnd}). Its role comes from the block the connector is mounted on: a receiver and a
 * source on a Signal Circuit face, a receiver on the Signal Gearbox, a source on a Sensor Pedestal, a plain relay elsewhere.
 */
public class ConnectorBlockEntity extends BlockEntity implements WireEnd.Host {
    private static final Vec3 CENTRE = new Vec3(0.5, 0.5, 0.5);

    private final WireEnd end = new WireEnd(this, 0);
    private final List<WireEnd> ends = List.of(end);

    public ConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.CONNECTOR_BE.get(), pos, state);
    }

    public WireEnd end() {
        return end;
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    /** The post's tip sits at the block centre whichever face the connector is on. */
    @Override
    public Vec3 anchor(WireEnd end) {
        return CENTRE;
    }

    @Override
    public boolean big(WireEnd end) {
        return ((ConnectorBlock) getBlockState().getBlock()).big;
    }

    /** Only a connector on a block of this mod that reads its faces (the circuit, the gearbox) is a receiver; it alone searches and stores signals. */
    @Override
    public boolean receiver(WireEnd end) {
        BlockState b = level.getBlockState(base());
        // a pedestal's connectors are sources; a plate has posts of its own, and a connector cannot stand on one
        if (big(end) || b.getBlock() instanceof SensorPedestalBlock || b.getBlock() instanceof PlateBlock) return false;
        return Int16stone.MODID.equals(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace());
    }

    @Override
    public void signalsChanged(WireEnd end, boolean notify) {
        // no client reads a connector's signals: the circuit and the gearbox read them on the server
        setChanged();
        if (notify) level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    /** What the connector emits on each channel (NONE where nothing): a circuit face's output, or a pedestal's sensor reading. */
    @Override
    public void sources(WireEnd end, int[] out) {
        BlockPos base = base();
        if (!level.isLoaded(base)) return;
        Direction face = getBlockState().getValue(ConnectorBlock.FACING);
        if (level.getBlockEntity(base) instanceof SignalCircuitBlockEntity c) {
            for (int k = 0; k < out.length; k++) out[k] = c.outputOn(face, k);
        } else if (level.getBlockState(base).getBlock() instanceof SensorPedestalBlock) {
            Arrays.fill(out, SensorReadings.read(level, base, face));
        }
    }

    /** The block this connector is mounted on. */
    public BlockPos base() {
        return worldPosition.relative(getBlockState().getValue(ConnectorBlock.FACING).getOpposite());
    }

    // NeoForge calls this on both sides once the block entity is in the level.
    @Override
    public void onLoad() {
        super.onLoad();
        end.onLoad();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        end.onRemoved();
    }

    public void serverTick() {
        end.serverTick();
    }

    /** Silently refreshes the receiver on {@code face} of {@code base} and returns its signals, or null if there is none. */
    public static int[] refreshFace(Level level, BlockPos base, Direction face) {
        BlockPos c = base.relative(face);
        if (!level.isLoaded(c) || !(level.getBlockEntity(c) instanceof ConnectorBlockEntity be)
                || be.getBlockState().getValue(ConnectorBlock.FACING) != face || !be.receiver(be.end)) return null;
        be.end.refresh(false);
        return be.end.signals();
    }

    /** Every receiver reachable from the connector at {@code start} over any wire recomputes now and notifies its block on a change. */
    public static void propagate(Level level, BlockPos start) {
        WireEnd.propagate(level, new WireEnd.Node(start, 0));
    }

    /** Drops the level's memo: a link or a connector's role changed. */
    public static void invalidate(Level level) {
        WireEnd.invalidate(level);
    }

    /** The block at {@code base} emits something new: the connectors on its faces are read again. */
    public static void sourceChanged(Level level, BlockPos base) {
        for (Direction d : Direction.values()) WireEnd.forget(level, new WireEnd.Node(base.relative(d), 0));
    }

    private static List<ConnectorBlockEntity> receiversOn(Level level, BlockPos base) {
        List<ConnectorBlockEntity> out = new ArrayList<>();
        for (Direction d : Direction.values()) {
            BlockPos c = base.relative(d);
            if (level.isLoaded(c) && level.getBlockEntity(c) instanceof ConnectorBlockEntity be
                    && be.receiver(be.end) && be.getBlockState().getValue(ConnectorBlock.FACING) == d) {
                out.add(be);
            }
        }
        return out;
    }

    /** Per channel, the biggest signal the receiver connectors on {@code base} hold: what the gearbox turns into speed. */
    public static int[] read(Level level, BlockPos base) {
        int[] out = WireEnd.noSignals();
        for (ConnectorBlockEntity r : receiversOn(level, base)) {
            for (int k = 0; k < out.length; k++) out[k] = Math.max(out[k], r.end.signals()[k]);
        }
        return out;
    }

    // The end's tags sit at the root, as they always have: old saves and the in-world scripts read them there.
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        end.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        end.load(tag);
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
