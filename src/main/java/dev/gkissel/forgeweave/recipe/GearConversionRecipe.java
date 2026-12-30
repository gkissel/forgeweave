package dev.gkissel.forgeweave.recipe;

import java.util.Optional;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * {@link GearConversion} in a crafting grid of any size: one item and nothing else. One recipe covers every
 * item, so removing {@code forgeweave:gear_conversion} from a pack switches it off as well as the option does.
 *
 * <p>Any other recipe for the same single item goes first. Which of two matching recipes a grid uses is not
 * defined, and another mod's way to take a tool apart should not stop working because of this one.
 */
public class GearConversionRecipe extends CustomRecipe {

    public GearConversionRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return convert(input, level.registryAccess()).isPresent()
                && level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                        .noneMatch(other -> !(other.value() instanceof GearConversionRecipe) && other.value().matches(input, level));
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return convert(input, registries).map(GearConversion.Conversion::output).orElse(ItemStack.EMPTY);
    }

    private static Optional<GearConversion.Conversion> convert(CraftingInput input, HolderLookup.Provider registries) {
        if (input.ingredientCount() != 1) {
            return Optional.empty();
        }
        return input.items().stream().filter(stack -> !stack.isEmpty()).findFirst()
                .flatMap(stack -> GearConversion.of(registries, stack));
    }

    /** Nothing stays behind, not even a mod's tool that leaves itself in the grid when something is crafted with it. */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return NonNullList.withSize(input.size(), ItemStack.EMPTY);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeweaveRecipeSerializers.GEAR_CONVERSION.get();
    }
}
