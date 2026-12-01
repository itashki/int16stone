package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A client's edited Signal Circuit design (the NBT keys of the block entity; runtime fields are ignored). */
public record CircuitEditPayload(BlockPos pos, CompoundTag design) implements CustomPacketPayload {
    public static final Type<CircuitEditPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "circuit_edit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CircuitEditPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CircuitEditPayload::pos, ByteBufCodecs.COMPOUND_TAG, CircuitEditPayload::design, CircuitEditPayload::new);

    @Override
    public Type<CircuitEditPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, CircuitEditPayload::handle);
    }

    // playToServer handlers run on the network thread unless enqueued
    private void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.containerMenu instanceof SignalCircuitMenu menu && menu.pos.equals(pos) && menu.stillValid(player)
                    && player.level().getBlockEntity(pos) instanceof SignalCircuitBlockEntity be) {
                be.applyDesign(design, player);
                menu.sentRevision = be.designRevision(); // the author already has this design
            }
        });
    }
}
