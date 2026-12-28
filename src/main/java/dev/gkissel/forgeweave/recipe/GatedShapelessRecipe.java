package dev.gkissel.forgeweave.recipe;

import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * {@link GatedShapedRecipe} for a vanilla shapeless recipe: the block-to-ingot and dust recipes of the
 * metals {@link dev.gkissel.forgeweave.material.MaterialFamily} can switch off (issue #1336).
 */
public class GatedShapelessRecipe extends ShapelessRecipe {

    public static final MapCodec<GatedShapelessRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Recipe.CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(ShapelessRecipe::result),
            Ingredient.CODEC.listOf(1, ShapedRecipePattern.getMaxWidth() * ShapedRecipePattern.getMaxHeight())
                    .fieldOf("ingredients").forGetter(recipe -> recipe.ingredients))
            .apply(instance, GatedShapelessRecipe::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, GatedShapelessRecipe> STREAM_CODEC = StreamCodec.composite(
            Recipe.CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            CraftingRecipe.CraftingBookInfo.STREAM_CODEC, recipe -> recipe.bookInfo,
            ItemStackTemplate.STREAM_CODEC, ShapelessRecipe::result,
            Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), recipe -> recipe.ingredients,
            GatedShapelessRecipe::new);

    public GatedShapelessRecipe(ShapelessRecipe recipe) {
        this(new Recipe.CommonInfo(recipe.showNotification()),
                new CraftingRecipe.CraftingBookInfo(recipe.category(), recipe.group()), recipe.result(),
                recipe.ingredients);
    }

    public GatedShapelessRecipe(Recipe.CommonInfo commonInfo, CraftingRecipe.CraftingBookInfo bookInfo,
            ItemStackTemplate result, List<Ingredient> ingredients) {
        super(commonInfo, bookInfo, result, ingredients);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return familyEnabled() && super.matches(input, level);
    }

    /** Whether the result may be made right now; recipe viewers hide this recipe while it may not. */
    public boolean familyEnabled() {
        return ContentFamilies.itemEnabled(result().item().value());
    }

    /** Seared blocks come out in the look of the blocks that go in, see {@link SearedLook#carry}. */
    @Override
    public ItemStack assemble(CraftingInput input) {
        return SearedLook.carry(input.items(), super.assemble(input));
    }

    /** The vanilla parent pins its own serializer type; ours encodes this subclass, which is all dispatch needs. */
    @Override
    @SuppressWarnings("unchecked")
    public RecipeSerializer<ShapelessRecipe> getSerializer() {
        return (RecipeSerializer<ShapelessRecipe>) (RecipeSerializer<?>) ForgeweaveRecipeSerializers.GATED_SHAPELESS.get();
    }

    /** Serializer for {@link GatedShapelessRecipe}. */
    public static final class Serializer {
        public static final RecipeSerializer<GatedShapelessRecipe> INSTANCE = new RecipeSerializer<>(CODEC, STREAM_CODEC);

        private Serializer() {}
    }
}
