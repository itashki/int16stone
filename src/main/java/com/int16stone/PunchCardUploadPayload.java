package com.int16stone;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A circuit design imported from a file, to be written onto the main-hand punch card. */
public record PunchCardUploadPayload(CompoundTag design) implements CustomPacketPayload {
    public static final Type<PunchCardUploadPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "punch_card_upload"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PunchCardUploadPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, PunchCardUploadPayload::design, PunchCardUploadPayload::new);

    @Override
    public Type<PunchCardUploadPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, PunchCardUploadPayload::handle);
    }

    // playToServer handlers run on the network thread unless enqueued
    private void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            var stack = player.getMainHandItem();
            if (player.containerMenu instanceof PunchCardTableMenu menu && menu.stillValid(player) && stack.getItem() instanceof PunchCardItem)
                PunchCardItem.write(stack, InteractionHand.MAIN_HAND, player, SignalCircuitBlockEntity.card(SignalCircuitBlockEntity.read(design)));
        });
    }
}
