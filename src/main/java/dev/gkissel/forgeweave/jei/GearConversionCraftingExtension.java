package dev.gkissel.forgeweave.jei;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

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

    @Override
    public void setRecipe(RecipeHolder<GearConversionRecipe> holder, IRecipeLayoutBuilder builder, ICraftingGridHelper helper,
            IFocusGroup focuses) {
        List<GearConversion.Example> examples = Minecraft.getInstance().level == null ? List.of()
                : GearConversion.examples(Minecraft.getInstance().level.registryAccess());
        List<ItemStack> inputs = examples.stream().map(GearConversion.Example::input).toList();
        List<IRecipeSlotBuilder> grid = helper.createAndSetInputs(builder, List.of(inputs), 1, 1);
        IRecipeSlotBuilder output = helper.createAndSetOutputs(builder, examples.stream().map(GearConversion.Example::output).toList());
        builder.createFocusLink(grid.getFirst(), output);
    }

    @Override
    public int getWidth(RecipeHolder<GearConversionRecipe> holder) {
        return 1;
    }

    @Override
    public int getHeight(RecipeHolder<GearConversionRecipe> holder) {
        return 1;
    }
}
