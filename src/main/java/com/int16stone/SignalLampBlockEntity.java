package com.int16stone;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A Signal Lamp's pins: per pin a channel (-1 = all), a GUI setting read while the pin has no signal, and what it reads
 * now. The colour is synced to clients for the tint; the light level lives in the block state.
 */
public class SignalLampBlockEntity extends BlockEntity implements MenuProvider, PostHost {
    private final int[] channels = {-1, -1, -1, -1};
    private final int[] settings = SignalLamp.DEFAULTS.clone();
    private final int[] values = SignalLamp.DEFAULTS.clone();
    private final List<WireEnd> ends;

    public SignalLampBlockEntity(BlockPos pos, BlockState state) {
        super(Int16stone.SIGNAL_LAMP_BE.get(), pos, state);
        ends = WireEnd.create(this, SignalLamp.PINS);
    }

    private Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(SignalLampBlock.FACING) ? state.getValue(SignalLampBlock.FACING) : Direction.NORTH;
    }

    @Override
    public List<WireEnd> ends() {
        return ends;
    }

    @Override
    public Vec3 anchor(WireEnd end) {
        double[] p = SignalLamp.tip(facing().get3DDataValue(), end.port);
        return new Vec3(p[0] / 16, p[1] / 16, p[2] / 16);
    }

    @Override
    public WireEnd endAt(Vec3 local) {
        return ends.get(SignalLamp.nearest(facing().get3DDataValue(), local.x * 16, local.y * 16, local.z * 16));
    }

    @Override
    public boolean receiver(WireEnd end) {
        return true;
    }

    @Override
    public void sources(WireEnd end, int[] out) {
    }

    @Override
    public void signalsChanged(WireEnd end, boolean notify) {
        setChanged();
        if (notify) evaluate(true);
    }

    @Override
    public void serverTick() {
        PostHost.super.serverTick();
        evaluate(false); // the pins have just read their networks
    }

    /** The colour of the five lamp sides, 0xRRGGBB. */
    public int color() {
        return SignalLamp.rgb(values);
    }

    public int channel(int pin) {
        return channels[pin];
    }

    /** What pin {@code pin} reads now, searched afresh so a client gets it right too. */
    public int reading(int pin) {
        return SignalLamp.read(pin, ends.get(pin).networkSignals(), channels[pin], settings[pin]);
    }

    /** Reads the pins; a new colour is sent to clients, a new intensity becomes the block's light level. */
    public void evaluate() {
        evaluate(true);
    }

    private void evaluate(boolean reread) {
        if (level == null || level.isClientSide) return;
        int[] now = new int[SignalLamp.PINS];
        for (int i = 0; i < now.length; i++) {
            if (reread) ends.get(i).refresh(false);
            now[i] = SignalLamp.read(i, ends.get(i).signals(), channels[i], settings[i]);
        }
        if (Arrays.equals(now, values)) return;
        boolean recolor = SignalLamp.rgb(now) != color();
        System.arraycopy(now, 0, values, 0, now.length);
        setChanged();
        BlockState state = getBlockState();
        int light = values[SignalLamp.INTENSITY];
        if (state.getValue(SignalLampBlock.LIGHT) != light) {
            level.setBlock(worldPosition, state.setValue(SignalLampBlock.LIGHT, light), Block.UPDATE_ALL);
        }
        if (recolor) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Menu data, see {@link SignalLampMenu}. The server clamps what the menu sets. */
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            int pin = i % SignalLamp.PINS;
            return switch (i / SignalLamp.PINS) {
                case 0 -> channels[pin];
                case 1 -> settings[pin];
                default -> values[pin];
            };
        }

        @Override
        public void set(int i, int v) {
            int pin = i % SignalLamp.PINS;
            switch (i / SignalLamp.PINS) {
                case 0 -> channels[pin] = Mth.clamp(v, -1, SignalNetwork.CHANNELS - 1);
                case 1 -> settings[pin] = SignalLamp.clamp(pin, v);
                default -> { return; }
            }
            setChanged();
            evaluate();
        }

        @Override
        public int getCount() {
            return SignalLampMenu.SLOTS;
        }
    };

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new SignalLampMenu(id, data, ContainerLevelAccess.create(level, worldPosition));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        ends.forEach(WireEnd::onLoad);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ends.forEach(WireEnd::onRemoved);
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
        tag.putIntArray("channels", channels);
        tag.putIntArray("settings", settings);
        tag.putIntArray("values", values);
        WireEnd.saveAll(ends, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int old = color();
        // NBT can come from /data, so keep it in range
        int[] c = tag.getIntArray("channels"), s = tag.getIntArray("settings"), v = tag.getIntArray("values");
        for (int i = 0; i < SignalLamp.PINS; i++) {
            channels[i] = i < c.length ? Mth.clamp(c[i], -1, SignalNetwork.CHANNELS - 1) : -1;
            settings[i] = i < s.length ? SignalLamp.clamp(i, s[i]) : SignalLamp.DEFAULTS[i];
            values[i] = i < v.length ? SignalLamp.clamp(i, v[i]) : settings[i];
        }
        WireEnd.loadAll(ends, tag);
        // a new colour keeps the block state, so the client re-meshes the section itself
        if (level != null && level.isClientSide && color() != old) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }
}
