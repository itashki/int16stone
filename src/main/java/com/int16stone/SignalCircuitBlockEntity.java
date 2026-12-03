package com.int16stone;

import java.util.Arrays;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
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
        super(Int16stone.SIGNAL_CIRCUIT_BE.get(), pos, state);
        for (int[] r : lastInputs) Arrays.fill(r, NONE);
    }

    /** The sign ordinal on {@code face}. */
    public int sign(Direction face) {
        return circuit.signs[face.ordinal()];
    }

    /**
     * What the faces emit, per sign and channel: the circuit's outputs as of the last publish tick. The circuit itself
     * settles on {@link SignalClock}'s sample ticks, so like a gate the block takes one redstone tick.
     */
    private int[][] shown = circuit.outputs();

    /** What {@code face} emits on {@code channel}. */
    public int outputOn(Direction face, int channel) {
        return shown[sign(face)][channel];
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

    /** True until a full tag went out: the design or the signs changed (a load, {@link #applyDesign}, a face remap). */
    private boolean designChanged = true;

    private int designRevision;

    /** Rises with every change to the design or the signs; not saved, so a menu compares it with the one it last sent. */
    public int designRevision() {
        return designRevision;
    }

    /** {@link #sync} after a change to the design or the signs, so the next packet carries all of it. */
    public void syncDesign() {
        designChanged = true;
        designRevision++;
        sync();
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public void serverTick() {
        if (level == null || level.isClientSide || level.getGameTime() < graceEnd) return;
        if (SignalClock.samples(level.getGameTime())) sample();
        else publish();
    }

    /** A sample tick: reads each face's receiver and settles the circuit. */
    private void sample() {
        int[][] in = new int[Direction.values().length][];
        for (Direction d : Direction.values()) {
            int[] s = ConnectorBlockEntity.refreshFace(level, worldPosition, d);
            in[d.ordinal()] = s;
        }
        in = circuit.signInputs(in);
        lastInputs = in;
        if (circuit.tick(in, level.getGameTime(), Int16stoneConfig.OVERFLOW.get())) {
            level.removeBlock(worldPosition, false);
            level.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 2f, Level.ExplosionInteraction.BLOCK);
            return;
        }
        if (circuit.changed) setChanged(); // not every tick: that would keep the chunk dirty and rewrite it on every autosave
    }

    /** A publish tick: the faces take the circuit's new outputs, and every face whose output changed tells its network. */
    private void publish() {
        Direction[] changed = Arrays.stream(Direction.values())
                .filter(d -> !Arrays.equals(shown[sign(d)], circuit.out[sign(d)])).toArray(Direction[]::new);
        if (changed.length == 0) return;
        shown = circuit.outputs();
        sync();
        // every face first: a network that touches two faces must not settle on one new and one old output
        ConnectorBlockEntity.sourceChanged(level, worldPosition);
        for (Direction d : changed) ConnectorBlockEntity.propagate(level, worldPosition.relative(d));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        for (Tag t : tag.getList("nodes", Tag.TAG_COMPOUND)) { // a delay's history is the server's business
            ((CompoundTag) t).remove("line_t");
            ((CompoundTag) t).remove("line_v");
        }
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        if (designChanged) {
            designChanged = false;
            return ClientboundBlockEntityDataPacket.create(this);
        }
        return ClientboundBlockEntityDataPacket.create(this, (be, r) -> runtimeTag());
    }

    private CompoundTag runtimeTag() {
        Circuit.Runtime r = circuit.runtime();
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("runtimeOnly", true);
        tag.putIntArray("ids", r.ids());
        tag.putIntArray("output", r.output());
        tag.putLongArray("last", r.last());
        tag.putIntArray("q", r.q());
        byte[] prev = new byte[r.prev().length];
        for (int i = 0; i < prev.length; i++) prev[i] = (byte) (r.prev()[i] ? 1 : 0);
        tag.putByteArray("prev", prev);
        tag.putIntArray("out", r.out());
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.merge(write(circuit));
        // A delay's history goes to disk only: write() is also what the editor and the blueprints send.
        ListTag nodes = tag.getList("nodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < nodes.size(); i++) {
            GateOp.State st = circuit.nodes.get(i).st;
            if (st.lineTimes().length == 0) continue;
            nodes.getCompound(i).putLongArray("line_t", st.lineTimes());
            nodes.getCompound(i).putIntArray("line_v", st.lineValues());
        }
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
            if (n.settings.length > 0) t.putIntArray("settings", n.settings);
            t.putInt("output", n.output);
            t.putLong("last", n.last);
            t.putInt("q", n.st.q);
            t.putBoolean("prev", n.st.prev);
            nodes.add(t);
        }
        tag.put("nodes", nodes);
        tag.putInt("nextId", circuit.nextId);
        if (!circuit.name.isEmpty()) tag.putString("name", circuit.name);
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
        if (tag.getBoolean("runtimeOnly")) {
            byte[] p = tag.getByteArray("prev");
            boolean[] prev = new boolean[p.length];
            for (int i = 0; i < p.length; i++) prev[i] = p[i] != 0;
            circuit.applyRuntime(new Circuit.Runtime(tag.getIntArray("ids"), tag.getIntArray("output"), tag.getLongArray("last"), tag.getIntArray("q"), prev, tag.getIntArray("out")));
            shown = circuit.outputs();
            return;
        }
        designChanged = true;
        designRevision++;
        circuit = read(tag);
        shown = circuit.outputs();
    }

    public static Circuit read(CompoundTag tag) {
        // NBT can come from /data or an old world, so everything goes through the validator.
        Circuit c = new Circuit();
        int[] signs = tag.getIntArray("signs");
        if (signs.length == c.signs.length) System.arraycopy(signs, 0, c.signs, 0, signs.length);
        c.nextId = tag.getInt("nextId");
        c.name = cleanName(tag.getString("name"));
        for (Tag e : tag.getList("nodes", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            Circuit.Node n = Circuit.Node.of(t.getString("kind"));
            n.id = t.contains("id") ? t.getInt("id") : -1;
            n.x = t.getInt("x");
            n.y = t.getInt("y");
            n.value = t.getInt("value");
            if (t.contains("settings")) {
                int[] set = t.getIntArray("settings");
                System.arraycopy(set, 0, n.settings, 0, Math.min(set.length, n.settings.length));
            } else if (n.op == GateOp.TIMER) { // a timer saved before every gate kept its settings in one list
                if (t.contains("length")) n.settings[0] = t.getInt("length");
                if (t.contains("period")) n.settings[1] = t.getInt("period");
            }
            if (t.contains("output")) n.output = t.getInt("output");
            if (t.contains("last")) n.last = t.getLong("last");
            n.st.q = t.contains("q") ? t.getInt("q") : SignalNetwork.NONE;
            n.st.prev = t.getBoolean("prev");
            n.st.setLine(t.getLongArray("line_t"), t.getIntArray("line_v"));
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

    /** {@code name} as a circuit keeps it: one line, trimmed, at most {@link Circuit#MAX_NAME} chars. */
    public static String cleanName(String name) {
        name = name.replaceAll("[\\p{Cntrl}]", " ").replace("\u00a7", "").strip(); // no control characters or format codes
        return name.length() > Circuit.MAX_NAME ? name.substring(0, Circuit.MAX_NAME).strip() : name;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SignalCircuitMenu(id, ContainerLevelAccess.create(level, worldPosition), worldPosition, player);
    }

    /**
     * Applies an edited design from a client that has the menu open. Runtime state carries over per node id and kind. Any gate can be added: the GUI builds from nothing.
     */
    public void applyDesign(CompoundTag design, Player player) {
        Circuit c = read(design);
        c.reset(); // the payload's runtime fields are not trusted
        c.keepRuntime(circuit);
        circuit = c;
        syncDesign();
        // a reset or a sign move changes what faces emit without an output diff, so every face tells its network
        ConnectorBlockEntity.sourceChanged(level, worldPosition);
        for (Direction d : Direction.values()) ConnectorBlockEntity.propagate(level, worldPosition.relative(d));
    }

    /** The design only: no sides, no live outputs and no name (a blueprint keeps the name as its item name). */
    public static CompoundTag blueprint(Circuit c) {
        CompoundTag tag = write(c);
        tag.remove("signs");
        tag.remove("outputs");
        tag.remove("name");
        return tag;
    }

    /** Loads a blueprint's design, keeping this circuit's own signs; the circuit takes {@code name} unless it is blank. */
    public void applyBlueprint(CompoundTag blueprint, String name, Player player) {
        CompoundTag tag = blueprint.copy();
        tag.putIntArray("signs", circuit.signs);
        tag.putString("name", name.isBlank() ? circuit.name : name);
        applyDesign(tag, player);
    }
}
