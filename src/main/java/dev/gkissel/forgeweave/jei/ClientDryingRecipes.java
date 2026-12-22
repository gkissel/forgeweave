package dev.gkissel.forgeweave.jei;

import java.util.Collection;
import java.util.List;

import net.minecraft.world.item.crafting.RecipeHolder;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.recipe.DryingRecipe;
import dev.gkissel.forgeweave.recipe.ForgeweaveRecipeSerializers;

/**
 * The Drying Rack rows the server sent this client. A 26.2 client has no recipe manager, so the
 * server sends the {@code forgeweave:drying} type on every datapack sync ({@link
 * DryingRecipe#onDatapackSync}) and the recipe viewers read them from here. High priority so the
 * list is in place before a viewer reacts to the same event and builds its own.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class ClientDryingRecipes {
    private static volatile List<RecipeHolder<DryingRecipe>> recipes = List.of();

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onRecipesReceived(RecipesReceivedEvent event) {
        if (event.getRecipeTypes().contains(ForgeweaveRecipeSerializers.DRYING_TYPE.get())) {
            recipes = List.copyOf(event.getRecipeMap().byType(ForgeweaveRecipeSerializers.DRYING_TYPE.get()));
        }
    }

    /** The synced rows, empty before the first sync. */
    public static Collection<RecipeHolder<DryingRecipe>> get() {
        return recipes;
    }

    private ClientDryingRecipes() {}
}
