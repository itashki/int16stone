package com.int16stone;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The block entity of a plate with posts: one wire end per post, placed by the block ({@link PlateBlock#anchor}). */
public interface PostHost extends WireEnd.Host {
    @Override
    default Vec3 anchor(WireEnd end) {
        BlockState state = entity().getBlockState();
        return state.getBlock() instanceof PlateBlock plate ? plate.anchor(state, end.port) : new Vec3(0.5, 0.5, 0.5);
    }

    @Override
    default WireEnd endAt(Vec3 local) {
        BlockState state = entity().getBlockState();
        int port = state.getBlock() instanceof PlateBlock plate ? plate.postAt(state, local) : -1;
        return port < 0 || port >= ends().size() ? null : ends().get(port);
    }

    /** One server tick: the ends first (wire upkeep and fresh signals), then whatever the block itself does. */
    default void serverTick() {
        for (WireEnd e : ends()) e.serverTick();
    }

    /**
     * What a schematic keeps: the block's own data, but of its wires only the open ends by place,
     * never a UUID or a link, so a printed copy has its own identity.
     */
    default void writePrint(CompoundTag tag, HolderLookup.Provider registries) {
        tag.merge(entity().saveWithoutMetadata(registries));
        ListTag ports = new ListTag();
        for (WireEnd e : ends()) {
            CompoundTag t = new CompoundTag();
            e.writeOpenWires(t);
            ports.add(t);
        }
        tag.put("ports", ports);
    }
}
