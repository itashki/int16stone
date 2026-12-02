package com.int16stone;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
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

/** Right-click turns a horizontally facing int16stone block 90 degrees clockwise; sneak-right-click picks an int16stone block up. */
public class WrenchItem extends Item {
    public WrenchItem(Properties properties) {
        super(properties);
    }

    /** Tools whose useOn must reach the block, so a click with them does not open its GUI. */
    static boolean actsOnBlocks(ItemStack stack) {
        return stack.getItem() instanceof WrenchItem || stack.getItem() instanceof WireCoilItem || stack.getItem() instanceof CircuitBlueprintItem
                || stack.getItem() instanceof WireCutterItem;
    }

    /**
     * Whether a click must pass a block's GUI by: the main hand holds such a tool, or it holds the Portable Signal
     * Reader, which does nothing on a click, while the other hand holds one.
     */
    static boolean keepsClick(Player player) {
        return actsOnBlocks(player.getMainHandItem())
                || player.getMainHandItem().getItem() instanceof PortableReaderItem && actsOnBlocks(player.getOffhandItem());
    }

    /** The pickup runs here, not in useOn: NeoForge defers block updates (a connector breaking) until a server useOn ends, which is after the capture. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (ctx.getPlayer() == null || !ctx.getPlayer().isShiftKeyDown() || ctx.getHand() != InteractionHand.MAIN_HAND
                || !Int16stone.MODID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) return InteractionResult.PASS;
        if (ctx.getPlayer() instanceof ServerPlayer sp) pickUp(sp, (ServerLevel) level, pos, state);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (ctx.getPlayer() == null || ctx.getPlayer().isShiftKeyDown()
                || !Int16stone.MODID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) return InteractionResult.PASS;
        if (!state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            // a plate's posts turn with it and keep their wires, so no network changes
            level.setBlock(pos, state.rotate(Rotation.CLOCKWISE_90), UPDATE);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Non-null while a pickup breaks a block: every ItemEntity joining the level is cancelled and collected here. */
    private static List<ItemStack> captured;

    public static void onItemJoin(EntityJoinLevelEvent e) {
        if (captured != null && !e.getLevel().isClientSide && e.getEntity() instanceof ItemEntity item) {
            captured.add(item.getItem().copy());
            e.setCanceled(true);
        }
    }

    /** Breaks the block like the player would and hands every drop (block, connectors, coils) to the inventory. */
    private static void pickUp(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        List<ItemStack> drops = new ArrayList<>();
        // creative breaking drops no loot, so collect the block's own drops first, while its block entity exists
        if (player.isCreative()) drops.addAll(Block.getDrops(state, level, pos, level.getBlockEntity(pos), player, player.getMainHandItem()));
        captured = drops;
        try {
            player.gameMode.destroyBlock(pos);
        } finally {
            captured = null;
        }
        for (ItemStack stack : drops) player.getInventory().placeItemBackInInventory(stack);
    }

    private static final int UPDATE = net.minecraft.world.level.block.Block.UPDATE_ALL;
}
