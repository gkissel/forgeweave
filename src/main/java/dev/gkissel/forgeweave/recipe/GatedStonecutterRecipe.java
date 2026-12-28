package dev.gkissel.forgeweave.recipe;

import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * {@link GatedShapedRecipe} for the stonecutter: a vanilla stonecutting recipe that stops matching
 * while its result's content family is off. The {@code borderlessGlass} toggle reaches the borderless
 * clear glasses through it. The JSON is a plain {@code minecraft:stonecutting} body under another type,
 * and the recipe type stays vanilla's, so the stonecutter finds it as usual.
 *
 * <p>A 26.2 stonecutter never calls {@link #matches}. The recipe manager copies each recipe's {@link
 * #input} once per datapack load and sends the copies to clients, and the menu tests those. So the gate
 * also sits in the ingredient this hands out, {@link FamilyGatedIngredient}, which reads the toggle on
 * every test.
 */
public class GatedStonecutterRecipe extends StonecutterRecipe {

    public static final MapCodec<GatedStonecutterRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Recipe.CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            Ingredient.CODEC.fieldOf("ingredient").forGetter(recipe -> recipe.ungated),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(GatedStonecutterRecipe::result))
            .apply(instance, GatedStonecutterRecipe::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, GatedStonecutterRecipe> STREAM_CODEC = StreamCodec.composite(
            Recipe.CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            Ingredient.CONTENTS_STREAM_CODEC, recipe -> recipe.ungated,
            ItemStackTemplate.STREAM_CODEC, GatedStonecutterRecipe::result,
            GatedStonecutterRecipe::new);

    /** The ingredient as the JSON has it, which is what gets saved and sent. */
    private final Ingredient ungated;
    private final Ingredient gated;

    public GatedStonecutterRecipe(Recipe.CommonInfo commonInfo, Ingredient ingredient, ItemStackTemplate result) {
        super(commonInfo, ingredient, result);
        this.ungated = ingredient;
        this.gated = new FamilyGatedIngredient(ingredient, result.item()).toVanilla();
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return ContentFamilies.itemEnabled(result().item().value()) && super.matches(input, level);
    }

    /** Accepts nothing while the family is off, also for a machine that tests the ingredient by itself. */
    @Override
    public Ingredient input() {
        return gated;
    }

    /** The vanilla parent pins its own serializer type; ours encodes this subclass, which is all dispatch needs. */
    @Override
    @SuppressWarnings("unchecked")
    public RecipeSerializer<StonecutterRecipe> getSerializer() {
        return (RecipeSerializer<StonecutterRecipe>) (RecipeSerializer<?>)
                ForgeweaveRecipeSerializers.GATED_STONECUTTING.get();
    }

    /** A seared block that keeps a look keeps it through the stonecutter; its recipes name plain blocks only. */
    @Override
    public ItemStack assemble(SingleRecipeInput input) {
        return SearedLook.carry(List.of(input.item()), super.assemble(input));
    }

    /** Serializer for {@link GatedStonecutterRecipe}. */
    public static final class Serializer {
        public static final RecipeSerializer<GatedStonecutterRecipe> INSTANCE = new RecipeSerializer<>(CODEC, STREAM_CODEC);

        private Serializer() {}
    }
}
