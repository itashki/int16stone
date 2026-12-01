package com.int16stone;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The server's design of the circuit an open editor shows (the NBT keys of the block entity); the editor starts from it and takes each newer one. */
public record CircuitDesignPayload(int containerId, CompoundTag design) implements CustomPacketPayload {
    public static final Type<CircuitDesignPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "circuit_design"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CircuitDesignPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CircuitDesignPayload::containerId, ByteBufCodecs.COMPOUND_TAG, CircuitDesignPayload::design, CircuitDesignPayload::new);

    @Override
    public Type<CircuitDesignPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, CircuitDesignPayload::handle);
    }

    // playToClient handlers run on the network thread unless enqueued; only common classes here
    private void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof SignalCircuitMenu menu && menu.containerId == containerId) menu.design = design;
        });
    }
}
