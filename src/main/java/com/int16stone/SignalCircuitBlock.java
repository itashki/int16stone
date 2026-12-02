package com.int16stone;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The Signal Circuit: six signed faces, each an input and an output; the design lives in the block entity. */
public class SignalCircuitBlock extends Block implements EntityBlock {
    public SignalCircuitBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SignalCircuitBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (l, p, s, be) -> {
            if (be instanceof SignalCircuitBlockEntity c) c.evaluate();
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (WrenchItem.actsOnBlocks(player.getMainHandItem())) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SignalCircuitBlockEntity be) player.openMenu(be, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A wrench pickup keeps the design: the dropped circuit carries the block entity data. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.TOOL) instanceof ItemStack tool && tool.is(Int16stone.WRENCH.get())
                && params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof SignalCircuitBlockEntity be)
            drops.stream().filter(d -> d.is(asItem())).forEach(d -> be.saveToItem(d, params.getLevel().registryAccess()));
        return drops;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (level.getBlockEntity(pos) instanceof SignalCircuitBlockEntity c) c.evaluate();
    }
}
