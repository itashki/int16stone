package com.int16stone;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Right-click a connector (or a plate's post) to cut all of its wires, or aim at one hanging wire to cut just that one; each gives its coil back and shears.
 */
public class WireCutterItem extends Item {
    public WireCutterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        WireEnd end = WireEnd.aimed(level, pos, ctx.getClickLocation());
        if (end == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        boolean done = end.cutWires();
        if (done) level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 1);
        return InteractionResult.CONSUME;
    }
}
