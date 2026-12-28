package dev.gkissel.forgeweave.fabric.recipe;

import net.minecraft.world.item.crafting.Ingredient;

/** Added to {@code Ingredient}. */
public interface IngredientExtension {
    default boolean isCustom() {
        return ((Ingredient) (Object) this).getCustomIngredient() != null;
    }

    /** The items and tags of an ingredient that is not {@linkplain #isCustom() custom}. */
    default Ingredient.Value[] getValues() {
        return ((Ingredient) (Object) this).values;
    }

    /** Whether nothing fits it, such as a tag no mod fills. */
    default boolean hasNoItems() {
        return ((Ingredient) (Object) this).getItems().length == 0;
    }
}
