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

/** A circuit design imported from a file, to be written onto the main-hand blueprint (its {@code name} names the blueprint). {@code bytes}: what it took in the packet, 0 for one that was never encoded. */
public record BlueprintUploadPayload(CompoundTag design, int bytes) implements CustomPacketPayload {
    public BlueprintUploadPayload(CompoundTag design) {
        this(design, 0);
    }

    public static final Type<BlueprintUploadPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "blueprint_upload"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintUploadPayload> CODEC = StreamCodec.of(
            (b, p) -> ByteBufCodecs.COMPOUND_TAG.encode(b, p.design),
            b -> {
                int[] size = new int[1];
                return new BlueprintUploadPayload(Uploads.readSized(b, size), size[0]);
            });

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
            if (!Uploads.accept(player, bytes)) return;
            if (player.containerMenu instanceof DraftingTableMenu menu && menu.stillValid(player) && stack.getItem() instanceof CircuitBlueprintItem)
            {
                Circuit c = SignalCircuitBlockEntity.read(design);
                CircuitBlueprintItem.write(stack, InteractionHand.MAIN_HAND, player, SignalCircuitBlockEntity.blueprint(c), c.name);
            }
        });
    }
}
