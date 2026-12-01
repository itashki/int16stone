package com.aerostone;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.context.UseOnContext;

/** Copies a Signal Circuit's design (not its sides): an empty card saves, a filled card loads while sneaking. */
public class PunchCardItem extends Item {
    public PunchCardItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(Aerostone.CIRCUIT_DESIGN.get());
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof SignalCircuitBlockEntity be)) return InteractionResult.PASS;
        ItemStack stack = ctx.getItemInHand();
        Player player = ctx.getPlayer();
        boolean filled = stack.has(Aerostone.CIRCUIT_DESIGN.get());
        if (player == null || filled && !player.isShiftKeyDown()) return InteractionResult.PASS;
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (filled) {
            say(player, be.applyCard(stack.get(Aerostone.CIRCUIT_DESIGN.get()), player) ? "loaded" : "missing");
            return InteractionResult.CONSUME;
        }
        write(stack, ctx.getHand(), player, SignalCircuitBlockEntity.card(be.circuit()));
        say(player, "saved");
        return InteractionResult.CONSUME;
    }

    /** Writes {@code design} onto one card of {@code stack}: in place for a single card, else split off to the inventory. */
    static void write(ItemStack stack, net.minecraft.world.InteractionHand hand, Player player, net.minecraft.nbt.CompoundTag design) {
        if (stack.getCount() == 1) {
            stack.set(Aerostone.CIRCUIT_DESIGN.get(), design);
            return;
        }
        ItemStack filled = stack.copyWithCount(1);
        filled.set(Aerostone.CIRCUIT_DESIGN.get(), design);
        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, filled, false));
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.aerostone.punch_card." + key), true);
    }
}
