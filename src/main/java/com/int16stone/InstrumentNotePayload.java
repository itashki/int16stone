package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A change of an instrument block's note signal. It goes to every player tracking the block's chunk, not only those
 * within 64 blocks as a block event would, because a client keeps a held note sounding for as long as it has the block
 * loaded: one that missed the note off would hear the note again, never ending, when it came back near. Tracking the
 * chunk also reaches the players around a Sable ship, whose blocks sit in a plot far from the ship.
 */
public record InstrumentNotePayload(BlockPos pos, int signal) implements CustomPacketPayload {
    public static final Type<InstrumentNotePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Int16stone.MODID, "instrument_note"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InstrumentNotePayload> CODEC = StreamCodec.of(
            (b, p) -> {
                b.writeBlockPos(p.pos);
                b.writeInt(p.signal);
            },
            b -> new InstrumentNotePayload(b.readBlockPos(), b.readInt()));

    @Override
    public Type<InstrumentNotePayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, InstrumentNotePayload::handle);
    }

    // playToClient handlers run on the network thread unless enqueued; only common classes here
    private void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            Level level = context.player().level();
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof InstrumentBlock block && block.instrument != null) {
                InstrumentBlock.sink.note(level, pos, block.instrument, signal);
            }
        });
    }
}
