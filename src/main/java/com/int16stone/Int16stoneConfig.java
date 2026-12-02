package com.int16stone;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Int16stoneConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec.EnumValue<GateOp.Overflow> OVERFLOW = BUILDER
            .comment("How gate arithmetic behaves past the int16 range: SATURATE clamps, WRAP wraps around")
            .defineEnum("overflow", GateOp.Overflow.SATURATE);
    public static final ModConfigSpec SPEC = BUILDER.build();

    // config/int16stone-server.toml, sent to every client that joins, so both sides agree on the limit
    private static final ModConfigSpec.Builder SERVER_BUILDER = new ModConfigSpec.Builder();
    public static final int DEFAULT_CARD_BYTES = 128 << 10, DEFAULT_UPLOAD_RATE = 64 << 10;
    public static final ModConfigSpec.IntValue PUNCH_CARD_MAX_BYTES = SERVER_BUILDER
            .comment("The most data one Punch Card holds, in bytes (2 per signal). Uploads, edits and recordings past it are refused.",
                    "A card travels whole to every player who sees it held, and is saved whole wherever it lies, so keep it small:",
                    "a player can carry dozens. A card past about 2 MiB cannot be uploaded at all (one packet).")
            .defineInRange("punchCardMaxBytes", DEFAULT_CARD_BYTES, 2, 64 << 20);
    public static final ModConfigSpec.IntValue UPLOAD_BYTES_PER_SECOND = SERVER_BUILDER
            .comment("How many bytes per second one player may send the server as punch cards, blueprints and Signal Circuit edits.",
                    "A player may send a burst of 4 seconds' worth, or one full Punch Card if that is more, and then this rate. More is refused.")
            .defineInRange("uploadBytesPerSecond", DEFAULT_UPLOAD_RATE, 1024, 64 << 20);
    public static final ModConfigSpec SERVER_SPEC = SERVER_BUILDER.build();

    /** The most signals a Punch Card holds; the default while no world's config is loaded. */
    public static int maxCardSteps() {
        try {
            return PUNCH_CARD_MAX_BYTES.get() / 2;
        } catch (IllegalStateException notLoaded) {
            return DEFAULT_CARD_BYTES / 2;
        }
    }

    /** The bytes per second a player may upload; the default while no world's config is loaded. */
    public static int uploadBytesPerSecond() {
        try {
            return UPLOAD_BYTES_PER_SECOND.get();
        } catch (IllegalStateException notLoaded) {
            return DEFAULT_UPLOAD_RATE;
        }
    }

    private Int16stoneConfig() {}
}
