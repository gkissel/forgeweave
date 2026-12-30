package dev.gkissel.forgeweave.recipe;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.fabric.network.NeoForgeStreamCodecs;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * The root project's class of the same name, with a serializer that reads how many of the result a recipe makes.
 * Vanilla's always makes one, and NeoForge changes that for every furnace recipe.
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
    public static final class Serializer implements RecipeSerializer<GatedSmeltingRecipe> {
        public static final Serializer INSTANCE = new Serializer();

        private static final MapCodec<GatedSmeltingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(GatedSmeltingRecipe::getGroup),
                CookingBookCategory.CODEC.optionalFieldOf("category", CookingBookCategory.MISC).forGetter(GatedSmeltingRecipe::category),
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(recipe -> recipe.getIngredients().getFirst()),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.getResultItem(RegistryAccess.EMPTY)),
                Codec.FLOAT.optionalFieldOf("experience", 0.0F).forGetter(GatedSmeltingRecipe::getExperience),
                Codec.INT.optionalFieldOf("cookingtime", 200).forGetter(GatedSmeltingRecipe::getCookingTime))
                .apply(instance, GatedSmeltingRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, GatedSmeltingRecipe> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, GatedSmeltingRecipe::getGroup,
                NeoForgeStreamCodecs.enumCodec(CookingBookCategory.class), GatedSmeltingRecipe::category,
                Ingredient.CONTENTS_STREAM_CODEC, recipe -> recipe.getIngredients().getFirst(),
                ItemStack.STREAM_CODEC, recipe -> recipe.getResultItem(RegistryAccess.EMPTY),
                ByteBufCodecs.FLOAT, GatedSmeltingRecipe::getExperience,
                ByteBufCodecs.VAR_INT, GatedSmeltingRecipe::getCookingTime,
                GatedSmeltingRecipe::new);

        private Serializer() {}

        @Override
        public MapCodec<GatedSmeltingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, GatedSmeltingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
