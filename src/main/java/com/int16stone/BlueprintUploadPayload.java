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

/** A circuit design imported from a file, to be written onto the main-hand blueprint. */
public record BlueprintUploadPayload(CompoundTag design) implements CustomPacketPayload {
    public static final Type<BlueprintUploadPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "blueprint_upload"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintUploadPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, BlueprintUploadPayload::design, BlueprintUploadPayload::new);

    @Override
    public Type<BlueprintUploadPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, BlueprintUploadPayload::handle);
    }

    // playToServer handlers run on the network thread unless enqueued
    private void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            var stack = player.getMainHandItem();
            if (player.containerMenu instanceof DraftingTableMenu menu && menu.stillValid(player) && stack.getItem() instanceof CircuitBlueprintItem)
                CircuitBlueprintItem.write(stack, InteractionHand.MAIN_HAND, player, SignalCircuitBlockEntity.blueprint(SignalCircuitBlockEntity.read(design)));
        });
    }
}
