package com.int16stone;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a Punch Card holds (component {@code int16stone:card_signals}): int16 signals in order. Immutable: never change
 * the array it holds or hands out. Saved as a byte array, 2 bytes per signal.
 */
public final class CardSignals {
    public static final CardSignals EMPTY = new CardSignals(new short[0]);

    private final short[] values;
    private final int hash;

    private CardSignals(short[] values) {
        this.values = values;
        this.hash = Arrays.hashCode(values);
    }

    /** A card holding a copy of {@code values}. */
    public static CardSignals of(short[] values) {
        return values.length == 0 ? EMPTY : new CardSignals(values.clone());
    }

    /** The signals; shared, so read them only. */
    public short[] values() {
        return values;
    }

    public int size() {
        return values.length;
    }

    private static CardSignals fromBytes(ByteBuffer b) {
        short[] v = new short[b.remaining() / 2];
        b.asShortBuffer().get(v);
        return new CardSignals(v);
    }

    private ByteBuffer toBytes() {
        ByteBuffer b = ByteBuffer.allocate(values.length * 2);
        b.asShortBuffer().put(values);
        return b;
    }

    // no size limit here: a card saved under a bigger limit still loads
    public static final Codec<CardSignals> CODEC = Codec.BYTE_BUFFER.xmap(CardSignals::fromBytes, CardSignals::toBytes);

    /**
     * Over the network the length comes first, and only signals that arrived are allocated. A card past the world's
     * limit (one recorded before the limit was lowered, or sent by a creative client) arrives cut to the limit.
     */
    public static final StreamCodec<ByteBuf, CardSignals> STREAM_CODEC = codec(false);
    /** For uploads: a card past the world's limit is refused, which drops the connection (the client checks first). */
    public static final StreamCodec<ByteBuf, CardSignals> UPLOAD_CODEC = codec(true);

    private static StreamCodec<ByteBuf, CardSignals> codec(boolean strict) {
        return new StreamCodec<>() {
            @Override
            public CardSignals decode(ByteBuf buf) {
                int n = VarInt.read(buf), keep;
                try {
                    keep = PunchCard.keep(n, buf.readableBytes(), Int16stoneConfig.maxCardSteps(), strict);
                } catch (IllegalArgumentException e) {
                    throw new DecoderException(e.getMessage());
                }
                short[] v = new short[keep];
                for (int i = 0; i < v.length; i++) v[i] = buf.readShort();
                buf.skipBytes((n - v.length) * 2);
                return v.length == 0 ? EMPTY : new CardSignals(v);
            }

            @Override
            public void encode(ByteBuf buf, CardSignals card) {
                // the other side cuts a card past the limit anyway, so the rest is not sent
                int n = strict ? card.values.length : Math.min(card.values.length, Int16stoneConfig.maxCardSteps());
                VarInt.write(buf, n);
                for (int i = 0; i < n; i++) buf.writeShort(card.values[i]);
            }
        };
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof CardSignals c && hash == c.hash && Arrays.equals(values, c.values);
    }

    @Override
    public int hashCode() {
        return hash;
    }
}
