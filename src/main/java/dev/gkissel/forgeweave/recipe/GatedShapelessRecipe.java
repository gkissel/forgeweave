package dev.gkissel.forgeweave.recipe;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * {@link GatedShapedRecipe} for a vanilla shapeless recipe: the block-to-ingot and dust recipes of the
 * metals {@link dev.gkissel.forgeweave.material.MaterialFamily} can switch off (issue #1336).
 */
public class GatedShapelessRecipe extends ShapelessRecipe {

    public static final MapCodec<GatedShapelessRecipe> CODEC =
            RecipeSerializer.SHAPELESS_RECIPE.codec().xmap(GatedShapelessRecipe::new, recipe -> recipe);
    public static final StreamCodec<RegistryFriendlyByteBuf, GatedShapelessRecipe> STREAM_CODEC =
            RecipeSerializer.SHAPELESS_RECIPE.streamCodec().map(GatedShapelessRecipe::new, recipe -> recipe);

    public GatedShapelessRecipe(ShapelessRecipe recipe) {
        // ponytail: getResultItem ignores its registries argument for a shapeless recipe.
        super(recipe.getGroup(), recipe.category(), recipe.getResultItem(RegistryAccess.EMPTY), recipe.getIngredients());
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return ContentFamilies.itemEnabled(getResultItem(RegistryAccess.EMPTY)) && super.matches(input, level);
    }

    /** Seared blocks come out in the look of the blocks that go in, see {@link SearedLook#carry}. */
    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return SearedLook.carry(input.items(), super.assemble(input, registries));
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeweaveRecipeSerializers.GATED_SHAPELESS.get();
    }

    /** Serializer for {@link GatedShapelessRecipe}. */
    public static final class Serializer implements RecipeSerializer<GatedShapelessRecipe> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public MapCodec<GatedShapelessRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, GatedShapelessRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
