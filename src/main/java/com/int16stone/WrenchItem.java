package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Right-click turns a horizontally facing int16stone block 90 degrees clockwise. */
public class WrenchItem extends Item {
    public WrenchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (ctx.getPlayer() == null || ctx.getPlayer().isShiftKeyDown() || !Int16stone.MODID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())
                || !state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            Direction old = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            level.setBlock(pos, state.rotate(Rotation.CLOCKWISE_90), UPDATE);
            if (level.getBlockEntity(pos) instanceof SignalGateBlockEntity gate) gate.rotated(old);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static final int UPDATE = net.minecraft.world.level.block.Block.UPDATE_ALL;
}
