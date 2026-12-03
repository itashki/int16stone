package com.int16stone;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** A shapeless recipe (so JEI lists it) whose result keeps the saved circuit design or card signals of the item in the grid. */
public class KeepBlueprintRecipe extends ShapelessRecipe {
    public static final RecipeSerializer<KeepBlueprintRecipe> SERIALIZER = new RecipeSerializer<>() {
        private final ShapelessRecipe.Serializer base = new ShapelessRecipe.Serializer();

        @Override
        public MapCodec<KeepBlueprintRecipe> codec() {
            return base.codec().xmap(KeepBlueprintRecipe::new, r -> r);
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, KeepBlueprintRecipe> streamCodec() {
            return base.streamCodec().map(KeepBlueprintRecipe::new, r -> r);
        }
    };

    private KeepBlueprintRecipe(ShapelessRecipe r) {
        super(r.getGroup(), r.category(), r.getResultItem(null), NonNullList.copyOf(r.getIngredients()));
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack out = super.assemble(input, registries);
        for (ItemStack in : input.items()) {
            if (in.has(Int16stone.CIRCUIT_DESIGN.get())) out.set(Int16stone.CIRCUIT_DESIGN.get(), in.get(Int16stone.CIRCUIT_DESIGN.get()));
            if (in.has(Int16stone.CARD_SIGNALS.get())) out.set(Int16stone.CARD_SIGNALS.get(), in.get(Int16stone.CARD_SIGNALS.get()));
            if (in.has(DataComponents.CUSTOM_NAME)) out.set(DataComponents.CUSTOM_NAME, in.get(DataComponents.CUSTOM_NAME));
        }
        return out;
    }

    @Override
    public net.minecraft.world.item.crafting.RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
