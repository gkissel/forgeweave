package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;

import dev.gkissel.forgeweave.recipe.GearConversion;
import dev.gkissel.forgeweave.recipe.GearConversionRecipe;

/**
 * Draws {@link GearConversionRecipe} as one page that cycles through every item that converts, always next
 * to what it becomes. Looking an item up stops the page on it.
 */
final class GearConversionCraftingExtension implements ICraftingCategoryExtension<GearConversionRecipe> {
    private static final int GRID = 3;
    private static final int MIDDLE = GRID * GRID / 2;

    @Override
    public void setRecipe(RecipeHolder<GearConversionRecipe> holder, IRecipeLayoutBuilder builder, ICraftingGridHelper helper,
            IFocusGroup focuses) {
        List<GearConversion.Example> examples = Minecraft.getInstance().level == null ? List.of()
                : GearConversion.examples(Minecraft.getInstance().level.registryAccess());
        List<ItemStack> inputs = examples.stream().map(GearConversion.Example::input).toList();
        // The whole grid and not a 1x1 recipe: JEI makes nine slots of either, and only here is it known which has the item.
        List<List<ItemStack>> slots = new ArrayList<>(Collections.nCopies(GRID * GRID, List.of()));
        slots.set(MIDDLE, inputs);
        List<IRecipeSlotBuilder> grid = helper.createAndSetInputs(builder, slots, GRID, GRID);
        IRecipeSlotBuilder output = helper.createAndSetOutputs(builder, examples.stream().map(GearConversion.Example::output).toList());
        builder.createFocusLink(grid.get(MIDDLE), output);
    }

    @Override
    public List<SlotDisplay> getIngredients(RecipeHolder<GearConversionRecipe> holder) {
        return Collections.nCopies(GRID * GRID, SlotDisplay.Empty.INSTANCE); // Only for the [+] button, which has nothing to fill in.
    }

    @Override
    public int getWidth(RecipeHolder<GearConversionRecipe> holder) {
        return GRID;
    }

    @Override
    public int getHeight(RecipeHolder<GearConversionRecipe> holder) {
        return GRID;
    }
}
