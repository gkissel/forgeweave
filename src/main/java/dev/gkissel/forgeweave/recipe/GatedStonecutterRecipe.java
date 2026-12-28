package dev.gkissel.forgeweave.recipe;

import java.util.List;
import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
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
 * {@link GatedShapedRecipe} for the stonecutter: a vanilla stonecutting recipe that stops matching
 * while its result's content family is off. The {@code borderlessGlass} toggle reaches the borderless
 * clear glasses through it. The JSON is a plain {@code minecraft:stonecutting} body under another type,
 * and the recipe type stays vanilla's, so the stonecutter finds it as usual.
 *
 * <p>The gate sits in the ingredient, not in {@link #matches}. The 26.1 stonecutter lists its cuts by
 * testing each recipe's ingredient, on the server and again on the client, and never calls
 * {@code matches}. Create's Mechanical Saw reads only the ingredient as well.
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

    /** The ingredient as the recipe file writes it; {@link #input()} is this behind the gate. */
    private final Ingredient ungated;

    public GatedStonecutterRecipe(Recipe.CommonInfo commonInfo, Ingredient ingredient, ItemStackTemplate result) {
        super(commonInfo, new GatedIngredient(ingredient, result.item()).toVanilla(), result);
        this.ungated = ingredient;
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
     * {@code base}, except that no stack passes while {@code result}'s content family is off. Read on
     * every test, so flipping the config needs no reload. {@link #items} keeps answering while it is
     * off, because vanilla reads it once per reload and drops a recipe whose ingredient is empty.
     */
    public record GatedIngredient(Ingredient base, Holder<Item> result) implements ICustomIngredient {

        public static final IngredientType<GatedIngredient> TYPE = new IngredientType<>(
                RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Ingredient.CODEC.fieldOf("base").forGetter(GatedIngredient::base),
                        BuiltInRegistries.ITEM.holderByNameCodec().fieldOf("result").forGetter(GatedIngredient::result))
                        .apply(instance, GatedIngredient::new)),
                StreamCodec.composite(
                        Ingredient.CONTENTS_STREAM_CODEC, GatedIngredient::base,
                        ByteBufCodecs.holderRegistry(Registries.ITEM), GatedIngredient::result,
                        GatedIngredient::new));

        @Override
        public boolean test(ItemStack stack) {
            return ContentFamilies.itemEnabled(result.value()) && base.test(stack);
        }

        @Override
        @SuppressWarnings("deprecation") // the only way to list another ingredient's items
        public Stream<Holder<Item>> items() {
            return base.items();
        }

        /** Not simple: what passes depends on the config, not only on the item. */
        @Override
        public boolean isSimple() {
            return false;
        }

        @Override
        public IngredientType<?> getType() {
            return TYPE;
        }

        @Override
        public SlotDisplay display() {
            return base.display();
        }
    }

    /** Serializer for {@link GatedStonecutterRecipe}. */
    public static final class Serializer {
        public static final RecipeSerializer<GatedStonecutterRecipe> INSTANCE = new RecipeSerializer<>(CODEC, STREAM_CODEC);

        private Serializer() {}
    }
}
