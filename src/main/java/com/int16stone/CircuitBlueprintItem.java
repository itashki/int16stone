package com.int16stone;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.context.UseOnContext;

/** Copies a Signal Circuit's design (not its sides): an empty blueprint saves, a filled blueprint loads while sneaking. */
public class CircuitBlueprintItem extends Item {
    private final DyeColor color; // null for the undyed blueprint

    public CircuitBlueprintItem(DyeColor color, Properties properties) {
        super(properties);
        this.color = color;
    }

    public DyeColor color() {
        return color;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (color == null) return super.getName(stack);
        return Component.translatable("item.int16stone.circuit_blueprint.colored", Component.translatable("color.minecraft." + color.getName()));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(Int16stone.CIRCUIT_DESIGN.get());
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof SignalCircuitBlockEntity be)) return InteractionResult.PASS;
        ItemStack stack = ctx.getItemInHand();
        Player player = ctx.getPlayer();
        boolean filled = stack.has(Int16stone.CIRCUIT_DESIGN.get());
        if (player == null) return InteractionResult.PASS;
        if (filled && !player.isShiftKeyDown()) {
            if (!ctx.getLevel().isClientSide) say(player, "sneak");
            return InteractionResult.PASS;
        }
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (filled) {
            be.applyBlueprint(stack.get(Int16stone.CIRCUIT_DESIGN.get()), PunchCardItem.name(stack), player);
            say(player, "loaded");
            return InteractionResult.CONSUME;
        }
        write(stack, ctx.getHand(), player, SignalCircuitBlockEntity.blueprint(be.circuit()), be.circuit().name);
        say(player, "saved");
        return InteractionResult.CONSUME;
    }

    /**
     * Writes {@code design} onto one blueprint of {@code stack}: in place for a single blueprint, else split off to the
     * inventory. A non-blank {@code name} becomes the blueprint's name; a blank one leaves its name as it is.
     */
    static void write(ItemStack stack, net.minecraft.world.InteractionHand hand, Player player, net.minecraft.nbt.CompoundTag design, String name) {
        ItemStack filled = stack.getCount() == 1 ? stack : stack.copyWithCount(1);
        filled.set(Int16stone.CIRCUIT_DESIGN.get(), design);
        if (!name.isBlank()) PunchCardItem.setName(filled, name);
        if (filled == stack) return;
        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, filled, false));
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.int16stone.circuit_blueprint." + key), true);
    }
}
