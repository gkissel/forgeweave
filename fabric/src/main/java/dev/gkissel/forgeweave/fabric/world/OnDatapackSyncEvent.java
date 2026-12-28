package dev.gkissel.forgeweave.fabric.world;

import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeType;

import dev.gkissel.forgeweave.fabric.event.Event;

/**
 * Asks which recipes clients need. NeoForge asks each time a client joins; Fabric takes the answer once and
 * sends them each time by itself, so this is posted once, when the mod is set up.
 */
public final class OnDatapackSyncEvent extends Event {
    /** Sends the recipes of {@code types}, whose serializers carry the same ids. */
    public void sendRecipes(RecipeType<?>... types) {
        for (RecipeType<?> type : types) {
            RecipeSynchronization.synchronizeRecipeSerializer(
                    BuiltInRegistries.RECIPE_SERIALIZER.getOptional(BuiltInRegistries.RECIPE_TYPE.getKey(type)).orElseThrow());
        }
    }
}
