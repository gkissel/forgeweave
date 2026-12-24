package dev.gkissel.forgeweave.jei;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.recipe.SmelteryFuel;

/**
 * One Melting display recipe: {@code inputs} -- already resolved to whichever items actually win
 * this {@code recipe.MeltingRecipe} entry under most-specific-wins ({@code
 * recipe.MeltingRecipe#resolve}, see {@link MeltingRecipes}) -- melt into {@code amount} mB of
 * {@code fluid} at {@code temperature}. {@code amount} is the recipe's own base value; {@code ore}
 * says whether {@code SmelteryCore}'s tier multiplier (issue #99) applies to it, which {@link
 * MeltingCategory} explains via a tooltip rather than baking a specific multiplier into the number
 * shown (docs/SCOPE.md M2: "melting recipes hold base amounts, the core multiplies"). {@code
 * processedOre} is the same for a recipe whose amount is already the Standard Core's yield.
 *
 * <p>{@code fuels} is issue #893's 1.12-parity addition: every {@code smeltery_fuel} registry entry
 * hot enough to melt this recipe (upstream's own {@code SmeltingRecipeWrapper} filter, {@code
 * fs.getFluid().getTemperature(fs) >= temperature}), ready for {@link MeltingCategory} to cycle
 * through the flame column the way upstream's JEI fuel tank does.
 */
public record MeltingDisplay(List<ItemStack> inputs, Fluid fluid, int amount, int temperature, boolean ore,
        boolean processedOre, List<SmelteryFuel> fuels) {

    /**
     * Under {@link #coreMultiplierNote()}, how much faster the better cores melt. Empty when they do
     * not, which is what the classic preset sets.
     */
    public Optional<Component> coreSpeedNote() {
        if (!(ore || processedOre)
                || Arrays.stream(SmelteryCore.values()).allMatch(core -> core.meltSpeed() == 1.0D)) {
            return Optional.empty();
        }
        return Optional.of(Component.translatable("jei.category.forgeweave.melting.core_speed",
                (Object[]) Arrays.stream(SmelteryCore.values()).map(SmelteryCore::meltSpeedText).toArray(String[]::new)));
    }

    /** The line both viewers add under the fluid when the core tier changes the amount. */
    public Optional<Component> coreMultiplierNote() {
        if (ore) {
            return Optional.of(Component.translatable("jei.category.forgeweave.melting.core_multiplier"));
        }
        return processedOre
                ? Optional.of(Component.translatable("jei.category.forgeweave.melting.processed_ore_multiplier"))
                : Optional.empty();
    }
}
