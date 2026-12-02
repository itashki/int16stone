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

/** A client's edited Signal Circuit design (the NBT keys of the block entity; runtime fields are ignored). {@code bytes}: what the design took in the packet, 0 for one that was never encoded. */
public record CircuitEditPayload(BlockPos pos, CompoundTag design, int bytes) implements CustomPacketPayload {
    public CircuitEditPayload(BlockPos pos, CompoundTag design) {
        this(pos, design, 0);
    }

    public static final Type<CircuitEditPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "circuit_edit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CircuitEditPayload> CODEC = StreamCodec.of(
            (b, p) -> {
                BlockPos.STREAM_CODEC.encode(b, p.pos);
                ByteBufCodecs.COMPOUND_TAG.encode(b, p.design);
            },
            b -> {
                BlockPos pos = BlockPos.STREAM_CODEC.decode(b);
                int[] size = new int[1];
                return new CircuitEditPayload(pos, Uploads.readSized(b, size), size[0]);
            });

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
                if (!Uploads.accept(player, bytes)) {
                    menu.sentRevision = -1; // the editor shows an edit the circuit did not take: send it the real design again
                    return;
                }
                be.applyDesign(design, player);
                menu.sentRevision = be.designRevision(); // the author already has this design
            }
        });
    }
}
