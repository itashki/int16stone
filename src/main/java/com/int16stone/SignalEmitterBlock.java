package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The Signal Emitter: its one post emits an int16 value (-32768..32767), set through a GUI, on all 16 channels. */
public class SignalEmitterBlock extends PostBlock {
    public SignalEmitterBlock(Properties properties) {
        super(properties, PostSpot.CENTRE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SignalEmitterBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (WrenchItem.actsOnBlocks(player.getMainHandItem())) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SignalEmitterBlockEntity be) player.openMenu(be);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
