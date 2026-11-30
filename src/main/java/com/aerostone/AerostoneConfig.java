package com.aerostone;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class AerostoneConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec.EnumValue<GateOp.Overflow> OVERFLOW = BUILDER
            .comment("How gate arithmetic behaves past the int16 range: SATURATE clamps, WRAP wraps around")
            .defineEnum("overflow", GateOp.Overflow.SATURATE);
    public static final ModConfigSpec SPEC = BUILDER.build();

    private AerostoneConfig() {}
}
