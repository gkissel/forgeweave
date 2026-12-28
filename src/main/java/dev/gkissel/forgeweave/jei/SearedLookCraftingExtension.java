package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;

import dev.gkissel.forgeweave.recipe.SearedLookRecipe;

/**
 * Draws a {@link SearedLookRecipe} as one page that cycles through every block it takes, the block going
 * in always the one coming out. A page per block would be more than a hundred of them.
 */
final class SearedLookCraftingExtension implements ICraftingCategoryExtension<SearedLookRecipe> {
    private static final int GRID = 3;

    @Override
    public void setRecipe(RecipeHolder<SearedLookRecipe> holder, IRecipeLayoutBuilder builder, ICraftingGridHelper helper,
            IFocusGroup focuses) {
        SearedLookRecipe recipe = holder.value();
        List<ItemStack> blocks = recipe.displayBlocks();
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (int slot = 0; slot < GRID * GRID; slot++) {
            inputs.add(slot == SearedLookRecipe.MAX_BLOCKS / 2 ? List.of(recipe.material().getItems()) : blocks);
        }
        List<IRecipeSlotBuilder> linked = new ArrayList<>(helper.createAndSetInputs(builder, inputs, GRID, GRID));
        linked.remove(SearedLookRecipe.MAX_BLOCKS / 2);
        linked.add(helper.createAndSetOutputs(builder, recipe.displayResults()));
        builder.createFocusLink(linked.toArray(IRecipeSlotBuilder[]::new));
    }

    @Override
    public int getWidth(RecipeHolder<SearedLookRecipe> holder) {
        return GRID;
    }

    @Override
    public int getHeight(RecipeHolder<SearedLookRecipe> holder) {
        return GRID;
    }
}
