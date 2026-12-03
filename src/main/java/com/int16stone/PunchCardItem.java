package com.int16stone;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * The Punch Card: a sequence of int16 signals ({@link CardSignals}, absent on a blank card), and the Punch Tape: a
 * sequence of steps of 16 signals, one per channel, kept flat (step-major) in the same component. Each dye colour is its
 * own item, like the Circuit Blueprint (dye recipes keep the signals). Edited on the Punch Card Table, filed on the Punch Card
 * Archive, recorded by the Punch Card Writer and played by the Punch Card Reader.
 */
public class PunchCardItem extends Item {
    /** The colour of an undyed card. */
    public static final int BLANK = 0xE8D8A8;

    /** Signals to a step: {@link PunchCard#CARD} for the Punch Card, {@link PunchCard#TAPE} for the Punch Tape (one per channel). */
    public final int width;

    /** The dye, null for the undyed card or tape. */
    public final DyeColor color;

    public PunchCardItem(int width, DyeColor color, Properties properties) {
        super(properties);
        this.width = width;
        this.color = color;
    }

    /** The rgb {@code stack} is drawn in: its dye's, else a 1.2.0 card's DYED_COLOR, else {@link #BLANK}. */
    public static int color(ItemStack stack) {
        if (stack.getItem() instanceof PunchCardItem p && p.color != null) return p.color.getTextureDiffuseColor() & 0xFFFFFF;
        return DyedItemColor.getOrDefault(stack, BLANK) & 0xFFFFFF;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (color == null) return super.getName(stack);
        return Component.translatable(width == PunchCard.CARD ? "item.int16stone.signal_punch_card.colored" : "item.int16stone.punch_tape.colored",
                Component.translatable("color.minecraft." + color.getName()));
    }

    /** The signals to a step of {@code stack}, 1 for anything but a tape. */
    public static int width(ItemStack stack) {
        return stack.getItem() instanceof PunchCardItem p ? p.width : PunchCard.CARD;
    }

    /** The most steps a card of this kind holds under the world's limit. */
    public int maxSteps() {
        return Int16stoneConfig.maxCardSteps() / width;
    }

    public static CardSignals signals(ItemStack stack) {
        return stack.getOrDefault(Int16stone.CARD_SIGNALS.get(), CardSignals.EMPTY);
    }

    /** {@code stack} holding {@code card}; a blank card holds nothing. */
    public static void set(ItemStack stack, CardSignals card) {
        if (card.size() == 0) stack.remove(Int16stone.CARD_SIGNALS.get());
        else stack.set(Int16stone.CARD_SIGNALS.get(), card);
    }

    /** The most characters a card's name holds, as at an anvil. */
    public static final int MAX_NAME = 50;

    /** The name a player gave {@code stack}, "" for none. */
    public static String name(ItemStack stack) {
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? "" : name.getString();
    }

    /** Names {@code stack} {@code name}; a blank name removes it. */
    public static void setName(ItemStack stack, String name) {
        name = net.minecraft.util.StringUtil.filterText(name).strip(); // no format codes or control characters, as at an anvil
        if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME).strip();
        if (name.isEmpty()) stack.remove(DataComponents.CUSTOM_NAME);
        else stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
    }

    /**
     * Writes {@code card}, and {@code name} unless it is null, onto one card of the held {@code stack}: in place for a
     * single card, else split off to the inventory.
     */
    public static void write(ItemStack stack, InteractionHand hand, Player player, CardSignals card, String name) {
        if (stack.getCount() == 1) {
            set(stack, card);
            if (name != null) setName(stack, name);
            return;
        }
        ItemStack one = stack.copyWithCount(1);
        set(one, card);
        if (name != null) setName(one, name);
        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, one, false));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(Int16stone.CARD_SIGNALS.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        int n = signals(stack).size() / width;
        tip.add((n == 0 ? Component.translatable("item.int16stone.signal_punch_card.blank")
                : Component.translatable(width == 1 ? "item.int16stone.signal_punch_card.signals" : "item.int16stone.punch_tape.steps", n))
                .withStyle(ChatFormatting.GRAY));
    }
}
