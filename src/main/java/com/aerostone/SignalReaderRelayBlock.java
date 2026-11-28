package com.aerostone;

import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Right-click shows the highest value fed in by dispatchers on the wire networks of the receiver connectors mounted on it. */
public class SignalReaderRelayBlock extends Block {
    public SignalReaderRelayBlock(Properties properties) {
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
            if (cs.is(Aerostone.RECEIVER_CONNECTOR.get()) && cs.getValue(ConnectorBlock.FACING) == d
                    && level.getBlockEntity(c) instanceof ConnectorBlockEntity be) {
                signal = Math.max(signal, SignalNetwork.maxSignal(be, b -> links(level, b), b -> source(level, b)));
            }
        }
        player.displayClientMessage(Component.translatable("message.aerostone.signal", signal), true);
        return InteractionResult.CONSUME;
    }

    // shortcut: unloaded parts of a network are skipped, fine while wires are short
    private static List<ConnectorBlockEntity> links(Level level, ConnectorBlockEntity be) {
        return be.links().stream().map(id -> ConnectorBlockEntity.find(level, id)).filter(Objects::nonNull).toList();
    }

    private static int source(Level level, ConnectorBlockEntity be) {
        if (be.type() != ConnectorType.DISPATCHER) return 0;
        BlockPos base = be.getBlockPos().relative(be.getBlockState().getValue(ConnectorBlock.FACING).getOpposite());
        return level.isLoaded(base) && level.getBlockEntity(base) instanceof SignalEmitterBlockEntity t
                ? t.signal() : 0;
    }
}
