package dev.gkissel.forgeweave.fabric.recipe;

import net.minecraft.core.HolderSet;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

/** Added to {@code Ingredient}. */
public interface IngredientExtension {
    default boolean isCustom() {
        return ((Ingredient) this).getCustomIngredient() != null;
    }

    /** The items of an ingredient that is not {@linkplain #isCustom() custom}. */
    default HolderSet<Item> getValues() {
        return ((Ingredient) this).values;
    }
}
