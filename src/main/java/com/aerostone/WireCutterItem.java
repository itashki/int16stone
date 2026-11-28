package com.aerostone;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Right-click a connector to cut all of its wires, or aim at one hanging wire to cut just that one; each gives its coil back. */
public class WireCutterItem extends Item {
    public WireCutterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof ConnectorBlockEntity be)) return InteractionResult.PASS;
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        be.cutWires();
        return InteractionResult.CONSUME;
    }
}
