package dev.gkissel.forgeweave.recipe;

import java.util.List;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCookingSerializer;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * {@link GatedShapedRecipe} for the furnace: a vanilla smelting recipe that stops matching while its
 * result's content family is off. The {@code gadgets} toggle reaches the slime channels through it. The
 * JSON is a plain {@code minecraft:smelting} body under another type, and the recipe type stays vanilla's.
 */
public class GatedSmeltingRecipe extends SmeltingRecipe {

    public GatedSmeltingRecipe(String group, CookingBookCategory category, Ingredient ingredient, ItemStack result,
            float experience, int cookingTime) {
        super(group, category, ingredient, result, experience, cookingTime);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return ContentFamilies.itemEnabled(getResultItem(RegistryAccess.EMPTY)) && super.matches(input, level);
    }

    /** Seared blocks come out in the look of the one that goes in, see {@link SearedLook#carry}. */
    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return SearedLook.carry(List.of(input.item()), super.assemble(input, registries));
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeweaveRecipeSerializers.GATED_SMELTING.get();
    }

    /** Serializer for {@link GatedSmeltingRecipe}. */
    public static final class Serializer extends SimpleCookingSerializer<GatedSmeltingRecipe> {
        public static final Serializer INSTANCE = new Serializer();

        private Serializer() {
            super(GatedSmeltingRecipe::new, 200);
        }
    }
}
