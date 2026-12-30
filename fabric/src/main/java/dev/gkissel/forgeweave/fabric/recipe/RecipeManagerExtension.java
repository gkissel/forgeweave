package dev.gkissel.forgeweave.fabric.recipe;

import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeMap;

/** Added to {@code RecipeManager}. */
public interface RecipeManagerExtension {
    default RecipeMap recipeMap() {
        return ((RecipeManager) this).recipes;
    }
}
