package com.aerostone;

import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A Signal Circuit's design and runtime state (the pure {@link Circuit}) and its glue to the connectors on its faces. */
public class SignalCircuitBlockEntity extends BlockEntity implements MenuProvider {
    private static final int NONE = SignalNetwork.NONE, CH = SignalNetwork.CHANNELS;
    private Circuit circuit = new Circuit();
    /** Sign-indexed inputs of the last {@link #evaluate}; not saved. */
    private int[][] lastInputs = new int[Direction.values().length][CH];

    public SignalCircuitBlockEntity(BlockPos pos, BlockState state) {
        super(Aerostone.SIGNAL_CIRCUIT_BE.get(), pos, state);
        for (int[] r : lastInputs) Arrays.fill(r, NONE);
    }

    /** The sign ordinal on {@code face}. */
    public int sign(Direction face) {
        return circuit.signs[face.ordinal()];
    }

    /** What {@code face} emits on {@code channel}. */
    public int outputOn(Direction face, int channel) {
        return circuit.out[sign(face)][channel];
    }

    /** The live runtime state, for the menu to read; do not modify. */
    public Circuit circuit() {
        return circuit;
    }

    public int[][] liveInputs() {
        return lastInputs;
    }

    /** Game time before which {@link #evaluate} does nothing. shortcut: only covers the load burst; partial networks while walking can still explode a DIVIDE/MODULO fed by a comparator or clock a flip-flop. */
    private long graceEnd;

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) graceEnd = level.getGameTime() + 20; // far hops of the networks may not be loaded yet
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Reads each face's receiver, settles the circuit, and propagates from every face whose output changed. */
    public void evaluate() {
        if (level == null || level.isClientSide || level.getGameTime() < graceEnd) return;
        int[][] in = new int[Direction.values().length][];
        for (Direction d : Direction.values()) {
            int[] s = ConnectorBlockEntity.refreshFace(level, worldPosition, d);
            in[d.ordinal()] = s;
        }
        in = circuit.signInputs(in);
        lastInputs = in;
        int[][] before = circuit.outputs();
        if (circuit.tick(in, level.getGameTime(), AerostoneConfig.OVERFLOW.get())) {
            level.removeBlock(worldPosition, false);
            level.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 2f, Level.ExplosionInteraction.BLOCK);
            return;
        }
        // all state is committed in the circuit before any propagation can re-enter evaluate
        setChanged();
        Direction[] changed = Arrays.stream(Direction.values())
                .filter(d -> !Arrays.equals(before[sign(d)], circuit.out[sign(d)])).toArray(Direction[]::new);
        if (changed.length == 0) return;
        sync();
        for (Direction d : changed) ConnectorBlockEntity.propagate(level, worldPosition.relative(d));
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
        tag.merge(write(circuit));
    }

    /** The NBT keys of docs/plans/signal-circuit.md; also the edit payload's design. */
    public static CompoundTag write(Circuit circuit) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("signs", circuit.signs);
        ListTag nodes = new ListTag();
        for (Circuit.Node n : circuit.nodes) {
            CompoundTag t = new CompoundTag();
            t.putInt("id", n.id);
            t.putString("kind", n.kind());
            t.putInt("x", n.x);
            t.putInt("y", n.y);
            t.putInt("value", n.value);
            t.putInt("length", n.length);
            t.putInt("period", n.period);
            t.putInt("output", n.output);
            t.putLong("last", n.last);
            t.putInt("q", n.st.q);
            t.putBoolean("prev", n.st.prev);
            nodes.add(t);
        }
        tag.put("nodes", nodes);
        tag.putInt("nextId", circuit.nextId);
        ListTag wires = new ListTag();
        for (Circuit.Wire w : circuit.wires) {
            CompoundTag t = new CompoundTag();
            t.putInt("from", w.from());
            t.putInt("to", w.to());
            t.putInt("port", w.port());
            t.putInt("channel", w.channel());
            wires.add(t);
        }
        tag.put("wires", wires);
        tag.putIntArray("outputs", Arrays.stream(circuit.out).flatMapToInt(Arrays::stream).toArray());
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        circuit = read(tag);
    }

    public static Circuit read(CompoundTag tag) {
        // NBT can come from /data or an old world, so everything goes through the validator.
        Circuit c = new Circuit();
        int[] signs = tag.getIntArray("signs");
        if (signs.length == c.signs.length) System.arraycopy(signs, 0, c.signs, 0, signs.length);
        c.nextId = tag.getInt("nextId");
        for (Tag e : tag.getList("nodes", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            Circuit.Node n = Circuit.Node.of(t.getString("kind"));
            n.id = t.contains("id") ? t.getInt("id") : -1;
            n.x = t.getInt("x");
            n.y = t.getInt("y");
            n.value = t.getInt("value");
            if (t.contains("length")) n.length = t.getInt("length");
            if (t.contains("period")) n.period = t.getInt("period");
            if (t.contains("output")) n.output = t.getInt("output");
            if (t.contains("last")) n.last = t.getLong("last");
            n.st.q = t.getInt("q");
            n.st.prev = t.getBoolean("prev");
            c.nodes.add(n);
        }
        for (Tag e : tag.getList("wires", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            c.wires.add(new Circuit.Wire(t.getInt("from"), t.getInt("to"), t.getInt("port"), t.contains("channel") ? t.getInt("channel") : -1));
        }
        c.sanitize();
        int[] out = tag.getIntArray("outputs");
        for (int i = 0; i < out.length && i < c.out.length * CH; i++) {
            int v = out[i];
            c.out[i / CH][i % CH] = v == NONE ? NONE : Mth.clamp(v, SignalNetwork.MIN_SIGNAL, SignalNetwork.MAX_SIGNAL);
        }
        return c;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SignalCircuitMenu(id, ContainerLevelAccess.create(level, worldPosition), worldPosition, player);
    }

    /** The design as the client sees it, for the editor's local copy. */
    public Circuit design() {
        return read(write(circuit));
    }

    /**
     * Applies an edited design from a client that has the menu open. Runtime state carries over per node id and kind; an added kind needs the item in the inventory (creative is exempt). Returns false if refused.
     */
    public boolean applyDesign(CompoundTag design, Player player) {
        Circuit c = read(design);
        c.reset(); // the payload's runtime fields are not trusted
        if (!player.getAbilities().instabuild) {
            for (Item item : Stream.concat(Stream.of(Aerostone.SIGNAL_EMITTER_ITEM.get()), Aerostone.GATE_ITEMS.stream().map(h -> h.get())).toList())
                if (count(c, item) > count(circuit, item) && !player.getInventory().contains(new ItemStack(item))) return false;
        }
        c.keepRuntime(circuit);
        circuit = c;
        sync();
        // a reset or a sign move changes what faces emit without an output diff, so every face tells its network
        for (Direction d : Direction.values()) ConnectorBlockEntity.propagate(level, worldPosition.relative(d));
        evaluate();
        return true;
    }

    /** The design only: no sides and no live outputs. */
    public static CompoundTag card(Circuit c) {
        CompoundTag tag = write(c);
        tag.remove("signs");
        tag.remove("outputs");
        return tag;
    }

    /** Loads a card's design, keeping this circuit's own signs. Returns false if a gate kind is missing. */
    public boolean applyCard(CompoundTag card, Player player) {
        CompoundTag tag = card.copy();
        tag.putIntArray("signs", circuit.signs);
        return applyDesign(tag, player);
    }

    private static int count(Circuit c, Item item) {
        return (int) c.nodes.stream().filter(n -> (n.emitter ? Aerostone.SIGNAL_EMITTER_ITEM.get() : Aerostone.GATE_ITEMS.get(n.op.ordinal()).get()) == item).count();
    }
}
