package dev.gkissel.forgeweave.emi;

import java.util.List;

import net.minecraft.resources.ResourceLocation;

import dev.emi.emi.api.recipe.EmiPatternCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.GeneratedSlotWidget;
import dev.emi.emi.api.widget.SlotWidget;

import dev.gkissel.forgeweave.recipe.GearConversion;

/**
 * Every {@link GearConversion.Example} on one page, the EMI side of the JEI plugin's
 * {@code GearConversionCraftingExtension}. EMI gives every slot of a recipe the same random sequence, so the
 * item going in is always the one coming out.
 */
final class GearConversionEmiRecipe extends EmiPatternCraftingRecipe {
    private final List<EmiStack> items;
    private final List<EmiStack> results;

    GearConversionEmiRecipe(ResourceLocation id, List<GearConversion.Example> examples) {
        super(List.of(EmiIngredient.of(examples.stream().map(example -> EmiStack.of(example.input())).toList())),
                EmiStack.EMPTY, id, true);
        items = examples.stream().map(example -> EmiStack.of(example.input())).toList();
        results = examples.stream().map(example -> EmiStack.of(example.output())).toList();
    }

    @Override
    public List<EmiStack> getOutputs() {
        return results;
    }

    @Override
    public SlotWidget getInputWidget(int slot, int x, int y) {
        return slot > 0 ? new SlotWidget(EmiStack.EMPTY, x, y)
                : new GeneratedSlotWidget(random -> items.get(random.nextInt(items.size())), unique, x, y);
    }

    @Override
    public SlotWidget getOutputWidget(int x, int y) {
        return new GeneratedSlotWidget(random -> results.get(random.nextInt(results.size())), unique, x, y);
    }
}
