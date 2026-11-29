package com.aerostone;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** Hold right-click on a hanging wire to show its network's signals in a table while held. */
public class PortableReaderItem extends Item {
    /** Client side: the last reading, drawn by the HUD while the reader is held. */
    public static int[] reading;
    public static long readingTick;

    public PortableReaderItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ConnectorBlockEntity.Hit hit = ConnectorBlockEntity.pick(player);
        if (hit == null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        if (level.isClientSide) remember(level, hit);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!level.isClientSide || !(entity instanceof Player player)) return;
        ConnectorBlockEntity.Hit hit = ConnectorBlockEntity.pick(player);
        if (hit != null) remember(level, hit);
    }

    private static void remember(Level level, ConnectorBlockEntity.Hit hit) {
        reading = hit.end().networkSignals();
        readingTick = level.getGameTime();
    }
}
