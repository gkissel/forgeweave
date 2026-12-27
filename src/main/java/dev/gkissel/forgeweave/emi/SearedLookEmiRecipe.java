package dev.gkissel.forgeweave.emi;

import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import dev.emi.emi.api.recipe.EmiPatternCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.GeneratedSlotWidget;
import dev.emi.emi.api.widget.SlotWidget;

import dev.gkissel.forgeweave.recipe.SearedLookRecipe;

/**
 * A {@link SearedLookRecipe} as one page that cycles through every block it takes, the EMI side of the
 * JEI plugin's {@code SearedLookCraftingExtension}. EMI gives every slot of a recipe the same random
 * sequence, so the block going in is always the one coming out.
 */
final class SearedLookEmiRecipe extends EmiPatternCraftingRecipe {
    private static final int MATERIAL_SLOT = SearedLookRecipe.MAX_BLOCKS / 2;

    private final List<EmiStack> blocks;
    private final List<EmiStack> results;

    SearedLookEmiRecipe(RecipeHolder<CraftingRecipe> holder, SearedLookRecipe recipe) {
        super(grid(recipe), EmiStack.EMPTY, holder.id(), false);
        blocks = recipe.displayBlocks().stream().map(EmiStack::of).toList();
        results = recipe.displayResults().stream().map(EmiStack::of).toList();
    }

    private static List<EmiIngredient> grid(SearedLookRecipe recipe) {
        EmiIngredient block = EmiIngredient.of(recipe.displayBlocks().stream().map(EmiStack::of).toList());
        return IntStream.rangeClosed(0, SearedLookRecipe.MAX_BLOCKS)
                .mapToObj(slot -> slot == MATERIAL_SLOT ? EmiIngredient.of(recipe.material()) : block).toList();
    }

    @Override
    public List<EmiStack> getOutputs() {
        return results;
    }

    @Override
    public SlotWidget getInputWidget(int slot, int x, int y) {
        return slot == MATERIAL_SLOT ? new SlotWidget(input.get(slot), x, y)
                : new GeneratedSlotWidget(random -> blocks.get(random.nextInt(blocks.size())), unique, x, y);
    }

    @Override
    public SlotWidget getOutputWidget(int x, int y) {
        return new GeneratedSlotWidget(random -> results.get(random.nextInt(results.size())), unique, x, y);
    }
}
