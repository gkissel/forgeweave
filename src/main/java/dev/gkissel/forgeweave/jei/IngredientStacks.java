package dev.gkissel.forgeweave.jei;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * One stack per item an {@link Ingredient} accepts, in its own order. 1.21.2 removed
 * {@code Ingredient#getItems()}; this builds the same list from {@link Ingredient#items()}, which
 * also covers NeoForge custom ingredients. No JEI import, same as {@link RecipeViewerContent}.
 */
public final class IngredientStacks {
    public static ItemStack[] of(Ingredient ingredient) {
        // A compound ingredient repeats an item that two of its parts name.
        return ingredient.items().distinct().map(ItemStack::new).toArray(ItemStack[]::new);
    }

    private IngredientStacks() {}
}
