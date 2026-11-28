package com.aerostone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Passes what the receiver connectors on it read on to the dispatcher connectors on it; the search in
 * {@code ConnectorBlockEntity} does the passing. It shows the number on its four sides.
 */
public class SignalReaderRelayBlock extends Block implements EntityBlock {
    public SignalReaderRelayBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SignalReaderRelayBlockEntity(pos, state);
    }
}
