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
    public static final int DEFAULT_CARD_BYTES = 1 << 20;
    public static final ModConfigSpec.IntValue PUNCH_CARD_MAX_BYTES = SERVER_BUILDER
            .comment("The most data one Punch Card holds, in bytes (2 per signal). Uploads, edits and recordings past it are refused.",
                    "Very large cards are heavy to save and to send to players; keep it well under NeoForge's splitPacketMaxSizeLimitMb.")
            .defineInRange("punchCardMaxBytes", DEFAULT_CARD_BYTES, 2, 64 << 20);
    public static final ModConfigSpec SERVER_SPEC = SERVER_BUILDER.build();

    /** The most signals a Punch Card holds; the default while no world's config is loaded. */
    public static int maxCardSteps() {
        try {
            return PUNCH_CARD_MAX_BYTES.get() / 2;
        } catch (IllegalStateException notLoaded) {
            return DEFAULT_CARD_BYTES / 2;
        }
    }

    private Int16stoneConfig() {}
}
