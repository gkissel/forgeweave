package dev.gkissel.forgeweave.fabric.recipe;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

/** Makes recipe types that know their name. */
public final class RecipeTypes {
    public static <T extends Recipe<?>> RecipeType<T> simple(Identifier id) {
        return new RecipeType<>() {
            @Override
            public String toString() {
                return id.toString();
            }
        };
    }

    private RecipeTypes() {}
}
