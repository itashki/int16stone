package com.aerostone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Right-click a connector to cut all of its wires, or aim at one hanging wire to cut just that one; each gives its coil back.
 * On a block wire it cuts the aimed side, or rejoins it when cut. Each cut or rejoin shears.
 */
public class WireCutterItem extends Item {
    public WireCutterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        boolean done;
        if (state.getBlock() instanceof WirePipeBlock wire) {
            // a hanging wire in front goes to useOnWire
            if (ctx.getPlayer() == null || ConnectorBlockEntity.pick(ctx.getPlayer()) != null) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            Vec3 o = ctx.getClickLocation().subtract(Vec3.atCenterOf(pos));
            int side = wire.aim(state, o.x, o.y, o.z, ctx.getClickedFace().get3DDataValue());
            done = side >= 0 && wire.toggle(state, level, pos, Direction.from3DDataValue(side));
        } else if (level.getBlockEntity(pos) instanceof ConnectorBlockEntity be) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            done = be.cutWires();
        } else {
            return InteractionResult.PASS;
        }
        if (done) level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 1);
        return InteractionResult.CONSUME;
    }
}
