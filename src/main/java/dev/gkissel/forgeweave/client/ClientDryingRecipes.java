package dev.gkissel.forgeweave.client;

import java.util.Collection;
import java.util.List;

import net.minecraft.world.item.crafting.RecipeHolder;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.recipe.DryingRecipe;
import dev.gkissel.forgeweave.recipe.DryingRecipeSync;
import dev.gkissel.forgeweave.recipe.ForgeweaveRecipeSerializers;

/**
 * The Drying Rack rows the server sent ({@link DryingRecipeSync}), for the JEI drying category: a
 * 26.1 client has no recipe manager to read them from. JEI rebuilds its lists on the same event at
 * its lowest priority, so these are in place before it asks.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class ClientDryingRecipes {
    private static List<RecipeHolder<DryingRecipe>> recipes = List.of();

    @SubscribeEvent
    static void onRecipesReceived(RecipesReceivedEvent event) {
        recipes = List.copyOf(event.getRecipeMap().byType(ForgeweaveRecipeSerializers.DRYING_TYPE.get()));
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        recipes = List.of();
    }

    /** What the server last sent, empty before the first join. */
    public static Collection<RecipeHolder<DryingRecipe>> all() {
        return recipes;
    }

    private ClientDryingRecipes() {}
}
