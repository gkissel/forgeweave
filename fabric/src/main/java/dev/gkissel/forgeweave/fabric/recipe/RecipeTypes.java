package dev.gkissel.forgeweave.fabric.recipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

/** Makes recipe types, see {@code calls.txt}. */
public final class RecipeTypes {
    public static <T extends Recipe<?>> RecipeType<T> simple(ResourceLocation id) {
        String name = id.toString();
        return new RecipeType<>() {
            @Override
            public String toString() {
                return name;
            }
        };
    }

    private RecipeTypes() {}
}
