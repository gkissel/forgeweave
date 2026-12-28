package dev.gkissel.forgeweave.recipe;

import java.util.List;
import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplay;

import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * {@link GatedShapedRecipe} for the stonecutter: a vanilla stonecutting recipe that stops working
 * while its result's content family is off. The {@code borderlessGlass} toggle reaches the borderless
 * clear glasses through it. The JSON is a plain {@code minecraft:stonecutting} body under another type,
 * and the recipe type stays vanilla's, so the stonecutter finds it as usual.
 *
 * <p>The gate sits in the ingredient, not in {@link #matches}. On 26.x the stonecutter never calls
 * {@code matches}: the server collects every stonecutting input once per reload, sends that list to
 * clients, and the menu tests the inputs on both sides. {@link GatedInput} reads the toggle on each of
 * those tests, so a flipped config needs no reload. {@code matches} tests the same ingredient.
 */
public class GatedStonecutterRecipe extends StonecutterRecipe {

    public static final MapCodec<GatedStonecutterRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Recipe.CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            Ingredient.CODEC.fieldOf("ingredient").forGetter(recipe -> recipe.base),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(GatedStonecutterRecipe::result))
            .apply(instance, GatedStonecutterRecipe::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, GatedStonecutterRecipe> STREAM_CODEC = StreamCodec.composite(
            Recipe.CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            Ingredient.CONTENTS_STREAM_CODEC, recipe -> recipe.base,
            ItemStackTemplate.STREAM_CODEC, GatedStonecutterRecipe::result,
            GatedStonecutterRecipe::new);
    @SuppressWarnings("hiding")
    public static final RecipeSerializer<GatedStonecutterRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

    /** The ingredient as the JSON has it, without the gate. */
    private final Ingredient base;

    public GatedStonecutterRecipe(Recipe.CommonInfo commonInfo, Ingredient ingredient, ItemStackTemplate result) {
        super(commonInfo, new GatedInput(ingredient, result.item()).toVanilla(), result);
        this.base = ingredient;
    }

    /** The vanilla parent pins its own serializer type; ours encodes this subclass, which is all dispatch needs. */
    @Override
    @SuppressWarnings("unchecked")
    public RecipeSerializer<StonecutterRecipe> getSerializer() {
        return (RecipeSerializer<StonecutterRecipe>) (RecipeSerializer<?>) ForgeweaveRecipeSerializers.GATED_STONECUTTING.get();
    }

    /** A seared block that keeps a look keeps it through the stonecutter; its recipes name plain blocks only. */
    @Override
    public ItemStack assemble(SingleRecipeInput input) {
        return SearedLook.carry(List.of(input.item()), super.assemble(input));
    }

    /**
     * {@code base}, except that nothing satisfies it while {@code result}'s content family is off.
     * {@link #items} ignores the toggle: the game caches it, and drops a recipe whose ingredient is
     * empty at load until the next reload.
     */
    public record GatedInput(Ingredient base, Holder<Item> result) implements ICustomIngredient {
        private static final MapCodec<GatedInput> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC.fieldOf("base").forGetter(GatedInput::base),
                Item.CODEC.fieldOf("result").forGetter(GatedInput::result))
                .apply(instance, GatedInput::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, GatedInput> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, GatedInput::base,
                ByteBufCodecs.holderRegistry(Registries.ITEM), GatedInput::result,
                GatedInput::new);
        public static final IngredientType<GatedInput> TYPE = new IngredientType<>(CODEC, STREAM_CODEC);

        @Override
        public boolean test(ItemStack stack) {
            return ContentFamilies.itemEnabled(result.value()) && base.test(stack);
        }

        @Override
        @SuppressWarnings("deprecation")
        public Stream<Holder<Item>> items() {
            return base.items();
        }

        @Override
        public boolean isSimple() {
            return false;
        }

        @Override
        public IngredientType<?> getType() {
            return ForgeweaveRecipeSerializers.GATED_INPUT.get();
        }

        @Override
        public SlotDisplay display() {
            return base.display();
        }
    }
}
