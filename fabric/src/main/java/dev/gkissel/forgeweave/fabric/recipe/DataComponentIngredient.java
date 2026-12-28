package dev.gkissel.forgeweave.fabric.recipe;

import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** Makes ingredients that look at an item's components. */
public final class DataComponentIngredient {
    /** Takes {@code stack}'s item with at least the components {@code stack} was given. */
    public static Ingredient of(boolean strict, ItemStack stack) {
        if (strict) {
            throw new UnsupportedOperationException("Fabric has no ingredient that forbids other components");
        }
        return DefaultCustomIngredients.components(stack);
    }

    private DataComponentIngredient() {}
}
