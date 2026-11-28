package com.aerostone;

import java.util.ArrayList;
import java.util.List;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A solid wire; its arms are its connections (see {@code joins}); a multi pipe carries every channel. */
public class WirePipeBlock extends PipeBlock implements EntityBlock {
    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);

    protected final boolean multi;

    public WirePipeBlock(boolean multi, Properties properties) {
        super(0.1875f, properties);
        this.multi = multi;
        // any() starts every boolean at true, so each arm is cleared
        BlockState state = stateDefinition.any().setValue(COLOR, WireCoilItem.DEFAULT_COLOR);
        for (var arm : PROPERTY_BY_DIRECTION.values()) state = state.setValue(arm, false);
        registerDefaultState(state);
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        return simpleCodec(p -> new WirePipeBlock(multi, p));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, COLOR);
    }

    public int channel(BlockState state) {
        return multi ? SignalNetwork.MULTI : state.getValue(COLOR).getId();
    }

    protected boolean joins(BlockState state, Direction d, BlockState neighbor) {
        // a connector standing on this pipe has no arm: it is linked by its cell (see links)
        if (neighbor.getBlock() instanceof ConnectorBlock) return !mounted(neighbor, d);
        // any block wire of this channel, so pipes and surface wires join, and colours meet multi wires only through a relay
        return neighbor.getBlock() instanceof WirePipeBlock w && w.channel(neighbor) == channel(state);
    }

    private static boolean mounted(BlockState connector, Direction d) {
        return connector.getValue(ConnectorBlock.ON_PIPE) && connector.getValue(ConnectorBlock.FACING) == d;
    }

    /** The cells this wire's arms reach; what the network search follows from it. */
    public List<BlockPos> links(BlockState state, Level level, BlockPos pos) {
        List<BlockPos> out = new ArrayList<>();
        for (Direction d : Direction.values()) {
            BlockState n = level.getBlockState(pos.relative(d));
            if (state.getValue(PROPERTY_BY_DIRECTION.get(d))
                    || n.getBlock() instanceof ConnectorBlock && mounted(n, d) && !WireBlockEntity.isCut(level, pos, d)) {
                out.add(pos.relative(d));
            }
        }
        return out;
    }

    /** Where a wire side leads when cuts are ignored: the far cell and its side leading back. */
    public record End(BlockPos pos, Direction back) {}

    public List<End> ends(BlockState state, BlockGetter level, BlockPos pos, Direction d) {
        BlockState n = level.getBlockState(pos.relative(d));
        boolean links = n.getBlock() instanceof ConnectorBlock || joins(state, d, n);
        return links ? List.of(new End(pos.relative(d), d.getOpposite())) : List.of();
    }

    /** Cuts the side {@code d} if it links somewhere, rejoins it if it is cut at either end; false when it leads nowhere. */
    public boolean toggle(BlockState state, Level level, BlockPos pos, Direction d) {
        List<End> ends = ends(state, level, pos, d);
        if (ends.isEmpty() || !(level.getBlockEntity(pos) instanceof WireBlockEntity be)) return false;
        boolean cut = WireBlockEntity.isCut(level, pos, d)
                || ends.stream().anyMatch(e -> WireBlockEntity.isCut(level, e.pos(), e.back()));
        be.cutSide(d, !cut);
        if (cut) {
            for (End e : ends) {
                if (level.getBlockEntity(e.pos()) instanceof WireBlockEntity far) far.cutSide(e.back(), false);
            }
        }
        return true;
    }

    /** The side aimed at (a {@code get3DDataValue} index) from the hit point's offset from the cell centre in blocks, or -1. */
    public int aim(BlockState state, double x, double y, double z, int face) {
        return WireAim.pipe(x, y, z, face);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction d, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        boolean arm = joins(state, d, neighbor) && !WireBlockEntity.isCut(level, pos, d)
                && !WireBlockEntity.isCut(level, neighborPos, d.getOpposite());
        return state.setValue(PROPERTY_BY_DIRECTION.get(d), arm);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WireBlockEntity(pos, state);
    }

    protected BlockState withArms(BlockState state, BlockPlaceContext ctx) {
        // BlockItem applies the colour only after placing, and the arms must be worked out for it
        BlockState colored = ctx.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY)
                .apply(state);
        return updateFromNeighbourShapes(colored, ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return withArms(defaultBlockState(), ctx);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (multi || !(stack.getItem() instanceof DyeItem dye) || dye.getDyeColor() == state.getValue(COLOR)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, updateFromNeighbourShapes(state.setValue(COLOR, dye.getDyeColor()), level, pos),
                    Block.UPDATE_ALL);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
