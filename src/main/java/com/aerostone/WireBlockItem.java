package com.aerostone;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;

/** A block wire's item; its colour rides in the block state component, so placing and dropping keep it. */
public class WireBlockItem extends BlockItem {
    public WireBlockItem(Block block, Properties properties) {
        // a default component, for the same stacking reason as the coil
        super(block, properties.component(DataComponents.BLOCK_STATE,
                BlockItemStateProperties.EMPTY.with(WirePipeBlock.COLOR, WireCoilItem.DEFAULT_COLOR)));
    }

    public static DyeColor color(ItemStack stack) {
        DyeColor c = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(WirePipeBlock.COLOR);
        return c != null ? c : WireCoilItem.DEFAULT_COLOR;
    }

    public static ItemStack stack(Item item, DyeColor color) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(WirePipeBlock.COLOR, color));
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId() + ".colored",
                Component.translatable("color.minecraft." + color(stack).getName()));
    }
}
