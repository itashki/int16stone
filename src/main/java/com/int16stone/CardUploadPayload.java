package com.int16stone;

import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Signals, and a name unless it is absent (blank clears it), for the Punch Card in the main hand, from the Punch Card Table's editor or a file imported on the Punch Card
 * Archive. Its codec refuses a card past the world's limit before allocating it ({@link CardSignals#UPLOAD_CODEC}), and
 * the handler takes it only while one of those menus is open on a held card and the player's {@link Uploads} budget has room.
 */
public record CardUploadPayload(CardSignals card, Optional<String> name) implements CustomPacketPayload {
    public static final Type<CardUploadPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "card_upload"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CardUploadPayload> CODEC =
            StreamCodec.composite(CardSignals.UPLOAD_CODEC.<RegistryFriendlyByteBuf>cast(), CardUploadPayload::card,
                    ByteBufCodecs.optional(ByteBufCodecs.stringUtf8(PunchCardItem.MAX_NAME)), CardUploadPayload::name, CardUploadPayload::new);

    @Override
    public Type<CardUploadPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, CardUploadPayload::handle);
    }

    // playToServer handlers run on the network thread unless enqueued
    private void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            var stack = player.getMainHandItem();
            if (!Uploads.accept(player, card.size() * 2L)) return;
            if (player.containerMenu instanceof HeldCardMenu menu && menu.stillValid(player) && stack.getItem() instanceof PunchCardItem
                    && card.size() <= Int16stoneConfig.maxCardSteps() && card.size() % PunchCardItem.width(stack) == 0)
                PunchCardItem.write(stack, InteractionHand.MAIN_HAND, player, card, name.orElse(null));
        });
    }
}
