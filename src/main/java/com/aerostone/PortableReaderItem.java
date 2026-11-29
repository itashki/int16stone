package com.aerostone;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** Hold right-click on a hanging wire to read its network on the action bar. */
public class PortableReaderItem extends Item {
    public PortableReaderItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ConnectorBlockEntity.Hit hit = ConnectorBlockEntity.pick(player);
        if (hit == null) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        if (!level.isClientSide) show(player, hit);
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
        if (level.isClientSide || !(entity instanceof Player player)) return;
        ConnectorBlockEntity.Hit hit = ConnectorBlockEntity.pick(player);
        if (hit != null) show(player, hit);
    }

    private static void show(Player player, ConnectorBlockEntity.Hit hit) {
        int[] signals = hit.end().networkSignals();
        MutableComponent out = Component.empty();
        for (int c : SignalNetwork.shownChannels(hit.channel(), signals)) {
            if (signals[c] == SignalNetwork.NONE) continue;
            if (!out.getSiblings().isEmpty()) out.append(" ");
            out.append(Component.translatable("color.minecraft." + DyeColor.byId(c).getName()))
                    .append(": " + signals[c]);
        }
        if (out.getSiblings().isEmpty()) out = Component.translatable("message.aerostone.signal.none");
        player.displayClientMessage(out, true);
    }
}
