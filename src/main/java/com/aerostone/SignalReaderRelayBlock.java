package com.aerostone;

import net.minecraft.world.level.block.Block;

/** Passes what the receiver connectors on it read on to the dispatcher connectors on it; the search in {@code ConnectorBlockEntity} does the passing. */
public class SignalReaderRelayBlock extends Block {
    public SignalReaderRelayBlock(Properties properties) {
        super(properties);
    }
}
