package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;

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
    @SuppressWarnings("deprecation") // the only way to list an ingredient's items
    public void setRecipe(RecipeHolder<SearedLookRecipe> holder, IRecipeLayoutBuilder builder, ICraftingGridHelper helper,
            IFocusGroup focuses) {
        SearedLookRecipe recipe = holder.value();
        List<ItemStack> blocks = recipe.displayBlocks();
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (int slot = 0; slot < GRID * GRID; slot++) {
            inputs.add(slot == SearedLookRecipe.MAX_BLOCKS / 2 ? recipe.material().items().map(ItemStack::new).toList() : blocks);
        }
        List<IRecipeSlotBuilder> linked = new ArrayList<>(helper.createAndSetInputs(builder, inputs, GRID, GRID));
        linked.remove(SearedLookRecipe.MAX_BLOCKS / 2);
        linked.add(helper.createAndSetOutputs(builder, recipe.displayResults()));
        builder.createFocusLink(linked.toArray(IRecipeSlotBuilder[]::new));
    }

    @Override
    public List<SlotDisplay> getIngredients(RecipeHolder<SearedLookRecipe> holder) {
        SlotDisplay block = holder.value().blocks().display();
        SlotDisplay material = holder.value().material().display();
        return IntStream.range(0, GRID * GRID)
                .mapToObj(slot -> slot == SearedLookRecipe.MAX_BLOCKS / 2 ? material : block).toList();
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
