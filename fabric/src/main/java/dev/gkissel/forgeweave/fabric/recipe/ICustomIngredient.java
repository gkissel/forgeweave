package dev.gkissel.forgeweave.fabric.recipe;

import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;

/** An ingredient with a test of its own. */
public interface ICustomIngredient extends CustomIngredient {
    /** Whether the listed items are the whole test. */
    boolean isSimple();

    IngredientType<?> getType();

    @Override
    default boolean requiresTesting() {
        return !isSimple();
    }

    @Override
    default CustomIngredientSerializer<?> getSerializer() {
        return getType().serializer();
    }
}
