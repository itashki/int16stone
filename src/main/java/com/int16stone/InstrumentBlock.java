package com.int16stone;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * An instrument block: a mouth at the front (FACING) that sings, a socket with one pin at the back. The pin reads a
 * note signal ({@link Instrument} has the format); clients synthesise the sound and open the mouth.
 * A dye sets the channel the pin reads (the same dye again goes back to the biggest channel).
 */
public class InstrumentBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** What a client does with a note event; set by the client, a no-op on a server. */
    public interface NoteSink {
        void note(Level level, BlockPos pos, Instrument instrument, int signal);
    }

    public static NoteSink sink = (level, pos, instrument, signal) -> {};

    public final Instrument instrument;

    public InstrumentBlock(Instrument instrument, Properties properties) {
        super(properties);
        this.instrument = instrument;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    // the mouth faces whoever placed it
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
        // the note format (see Instrument): the drums tune with the pitch bits and pick a sound with the variant bits
        tip.add(line("int16stone.instrument.format"));
        tip.add(line(instrument.drum ? "int16stone.instrument.format.tuning" : "int16stone.instrument.format.pitch"));
        tip.add(line("int16stone.instrument.format.volume"));
        tip.add(line("int16stone.instrument.format.late"));
        tip.add(line("int16stone.instrument.format.retrigger"));
        if (instrument.drum) tip.add(line(getDescriptionId() + ".variants"));
        tip.add(line("int16stone.instrument.format.channel"));
    }

    private static Component line(String key) {
        return Component.translatable(key).withStyle(ChatFormatting.DARK_GRAY);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof DyeItem dye) || !(level.getBlockEntity(pos) instanceof InstrumentBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            int c = dye.getDyeColor().getId();
            be.setChannel(be.channel() == c ? -1 : c);
            player.displayClientMessage(be.channel() < 0 ? Component.translatable("int16stone.instrument.channel_any")
                    : Component.translatable("int16stone.instrument.channel",
                            Component.translatable("color.minecraft." + DyeColor.byId(c).getName())), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        // the note's high byte and low byte (see InstrumentBlockEntity.send)
        if (level.isClientSide) sink.note(level, pos, instrument, (id & 0xff) << 8 | param & 0xff);
        return true; // the server sends it on to the clients nearby
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InstrumentBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : (l, p, s, be) -> {
            if (be instanceof InstrumentBlockEntity i) i.serverTick();
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide && !moved && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof WireEnd.Host host) {
            for (WireEnd e : host.ends()) e.cutWires();
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
