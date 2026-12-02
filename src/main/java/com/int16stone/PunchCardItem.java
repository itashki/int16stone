package com.int16stone;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;

/**
 * The Punch Card: a sequence of int16 signals ({@link CardSignals}, absent on a blank card), and the Punch Tape: a
 * sequence of steps of 16 signals, one per channel, kept flat (step-major) in the same component. Dyeable like leather
 * (tag {@code minecraft:dyeable}, colour in DYED_COLOR). Edited on the Punch Card Table, filed on the Punch Card
 * Archive, recorded by the Punch Card Writer and played by the Punch Card Reader.
 */
public class PunchCardItem extends Item {
    /** The colour of an undyed card. */
    public static final int BLANK = 0xE8D8A8;

    /** Signals to a step: {@link PunchCard#CARD} for the Punch Card, {@link PunchCard#TAPE} for the Punch Tape (one per channel). */
    public final int width;

    public PunchCardItem(int width, Properties properties) {
        super(properties);
        this.width = width;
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

    /** Writes {@code card} onto one card of the held {@code stack}: in place for a single card, else split off to the inventory. */
    public static void write(ItemStack stack, InteractionHand hand, Player player, CardSignals card) {
        if (stack.getCount() == 1) {
            set(stack, card);
            return;
        }
        ItemStack one = stack.copyWithCount(1);
        set(one, card);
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
