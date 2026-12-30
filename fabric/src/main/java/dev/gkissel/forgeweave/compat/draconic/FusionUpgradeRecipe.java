package dev.gkissel.forgeweave.compat.draconic;

import net.minecraft.world.item.crafting.RecipeSerializer;

import dev.gkissel.forgeweave.fabric.recipe.IngredientType;

/** Stands in for the root project's class while Draconic Evolution has no Fabric build. Nothing here is ever used. */
public final class FusionUpgradeRecipe {
    /** The recipe's file form. */
    public static final class Serializer {
        public static final RecipeSerializer<?> INSTANCE = null;

        private Serializer() {}
    }

    /** The ingredient that shows a catalyst. */
    public static final class CatalystDisplay {
        public static final IngredientType<?> TYPE = null;

        private CatalystDisplay() {}
    }

    private FusionUpgradeRecipe() {}
}
