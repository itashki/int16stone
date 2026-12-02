package com.int16stone;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.player.Player;

/**
 * The limit on what a player sends the server per second (punch cards, blueprints, circuit edits), from the SERVER
 * config. The server keeps an {@link UploadBudget} per player and refuses what does not fit; a client keeps its own
 * and holds an upload back first, so a screen never says "saved" for something the server then drops.
 */
public final class Uploads {
    private Uploads() {}

    private static final Map<UUID, UploadBudget> PLAYERS = new HashMap<>(); // the server thread's
    private static final UploadBudget OWN = new UploadBudget(); // the client's

    private static long rate() {
        return Int16stoneConfig.uploadBytesPerSecond();
    }

    private static long capacity() {
        return UploadBudget.capacity(rate(), Int16stoneConfig.maxCardSteps() * 2L);
    }

    /** Server side, before anything is done with an upload of {@code bytes}: false when the player sends too fast, who is then told. */
    public static boolean accept(Player player, long bytes) {
        UploadBudget budget = PLAYERS.computeIfAbsent(player.getUUID(), id -> new UploadBudget());
        long now = Util.getMillis();
        if (budget.take(now, bytes, rate(), capacity())) return true;
        player.displayClientMessage(waitMessage(budget.wait(now, bytes, rate(), capacity())), false);
        return false;
    }

    /** The player left: a returning one starts with a full bucket, which a rejoin takes longer than a refill to get. */
    public static void forget(Player player) {
        PLAYERS.remove(player.getUUID());
    }

    /** Client side, before sending {@code bytes}: 0 when it may go now (and it is taken), else the milliseconds to wait. */
    public static long hold(long bytes) {
        long now = Util.getMillis();
        return OWN.take(now, bytes, rate(), capacity()) ? 0 : OWN.wait(now, bytes, rate(), capacity());
    }

    public static Component waitMessage(long millis) {
        return Component.translatable("message.int16stone.upload.wait", Math.max(1, (millis + 999) / 1000));
    }

    /** The bytes {@code tag} takes in a packet. */
    public static int wireBytes(CompoundTag tag) {
        ByteBuf buf = Unpooled.buffer();
        try {
            ByteBufCodecs.COMPOUND_TAG.encode(buf, tag);
            return buf.readableBytes();
        } finally {
            buf.release();
        }
    }

    /** Reads a tag and says how many bytes it took, which is what a handler charges for it. */
    public static CompoundTag readSized(ByteBuf buf, int[] size) {
        int at = buf.readerIndex();
        CompoundTag tag = ByteBufCodecs.COMPOUND_TAG.decode(buf);
        size[0] = buf.readerIndex() - at;
        return tag;
    }
}
