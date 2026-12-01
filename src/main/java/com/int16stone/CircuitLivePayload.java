package com.int16stone;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Live values for the open Signal Circuit editor: node ids with their outputs, and the 96 input terminal values (sign*16+channel). */
public record CircuitLivePayload(int containerId, int[] ids, int[] outputs, int[] inputs) implements CustomPacketPayload {
    public static final Type<CircuitLivePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "circuit_live"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CircuitLivePayload> CODEC = StreamCodec.of(
            (b, p) -> {
                b.writeVarInt(p.containerId);
                b.writeVarIntArray(p.ids);
                b.writeVarIntArray(p.outputs);
                b.writeVarIntArray(p.inputs);
            },
            b -> new CircuitLivePayload(b.readVarInt(), b.readVarIntArray(), b.readVarIntArray(), b.readVarIntArray()));

    @Override
    public Type<CircuitLivePayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, CircuitLivePayload::handle);
    }

    // playToClient handlers run on the network thread unless enqueued; only common classes here
    private void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof SignalCircuitMenu menu && menu.containerId == containerId) {
                menu.liveIds = ids;
                menu.liveOutputs = outputs;
                menu.liveInputs = inputs;
            }
        });
    }
}
