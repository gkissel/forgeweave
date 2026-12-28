package dev.gkissel.forgeweave.recipe;

import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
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

    public GatedSmeltingRecipe(Recipe.CommonInfo commonInfo, AbstractCookingRecipe.CookingBookInfo bookInfo,
            Ingredient ingredient, ItemStackTemplate result, float experience, int cookingTime) {
        super(commonInfo, bookInfo, ingredient, result, experience, cookingTime);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return familyEnabled() && super.matches(input, level);
    }

    /** Whether the result may be made right now; recipe viewers hide this recipe while it may not. */
    public boolean familyEnabled() {
        return ContentFamilies.itemEnabled(result().item().value());
    }

    /** Seared blocks come out in the look of the one that goes in, see {@link SearedLook#carry}. */
    @Override
    public ItemStack assemble(SingleRecipeInput input) {
        return SearedLook.carry(List.of(input.item()), super.assemble(input));
    }

    /** The vanilla parent pins its own serializer type; ours encodes this subclass, which is all dispatch needs. */
    @Override
    @SuppressWarnings("unchecked")
    public RecipeSerializer<SmeltingRecipe> getSerializer() {
        return (RecipeSerializer<SmeltingRecipe>) (RecipeSerializer<?>) ForgeweaveRecipeSerializers.GATED_SMELTING.get();
    }

    /** Serializer for {@link GatedSmeltingRecipe}. */
    public static final class Serializer {
        public static final RecipeSerializer<GatedSmeltingRecipe> INSTANCE = new RecipeSerializer<>(
                cookingMapCodec(GatedSmeltingRecipe::new, 200), cookingStreamCodec(GatedSmeltingRecipe::new));

        private Serializer() {}
    }
}
