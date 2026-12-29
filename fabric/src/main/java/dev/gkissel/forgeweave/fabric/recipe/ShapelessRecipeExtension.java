package dev.gkissel.forgeweave.fabric.recipe;

import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** Added to {@code ShapelessRecipe}. */
public interface ShapelessRecipeExtension {
    default ItemStackTemplate result() {
        return ((ShapelessRecipe) this).result;
    }
}
