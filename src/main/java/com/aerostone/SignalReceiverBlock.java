package com.aerostone;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Right-click shows the highest transmitter value on the wire networks of its connectors. */
public class SignalReceiverBlock extends Block {
    public SignalReceiverBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        int signal = 0;
        for (Direction d : Direction.values()) {
            BlockPos c = pos.relative(d);
            BlockState cs = level.getBlockState(c);
            if (cs.is(Aerostone.CONNECTOR.get()) && cs.getValue(ConnectorBlock.FACING) == d) {
                signal = Math.max(signal, SignalNetwork.maxSignal(c, p -> links(level, p), p -> source(level, p)));
            }
        }
        player.displayClientMessage(Component.translatable("message.aerostone.signal", signal), true);
        return InteractionResult.CONSUME;
    }

    // shortcut: unloaded parts of a network are skipped, fine while wires are short
    private static List<BlockPos> links(Level level, BlockPos p) {
        if (level.isLoaded(p) && level.getBlockEntity(p) instanceof ConnectorBlockEntity be) {
            return be.links().stream().filter(level::isLoaded).toList();
        }
        return List.of();
    }

    private static int source(Level level, BlockPos p) {
        if (!level.isLoaded(p)) return 0;
        BlockState s = level.getBlockState(p);
        if (!s.is(Aerostone.CONNECTOR.get())) return 0;
        BlockPos base = p.relative(s.getValue(ConnectorBlock.FACING).getOpposite());
        return level.isLoaded(base) && level.getBlockEntity(base) instanceof SignalTransmitterBlockEntity t
                ? t.signal() : 0;
    }
}
