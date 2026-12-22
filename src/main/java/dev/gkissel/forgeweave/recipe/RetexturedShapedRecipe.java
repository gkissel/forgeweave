package dev.gkissel.forgeweave.recipe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * A shaped recipe that also copies whichever {@link BlockItem} ingredient was used into the
 * result's {@link ForgeweaveDataComponents#TEXTURE} component (issue #43: a table station retains
 * the wood it was crafted from). Modern Tinkers' Construct does this with a shaped-recipe subclass
 * that copies the input block onto the result's components; that real implementation lives in
 * Mantle, which is not in the 1.20.1 reference clone (see {@code PartBuilderBlock} javadoc), so this
 * is a fresh implementation of the same idea. No NOTICE.md row: nothing here is copied from either
 * reference clone.
 *
 * <p>It <em>extends</em> {@link ShapedRecipe} rather than reimplementing {@code CraftingRecipe}
 * (issue #68 fix 7). The earlier standalone implementation matched fine in a crafting table, but
 * nothing outside the recipe manager could tell it was shaped: recipe viewers type-test for {@code
 * ShapedRecipe} to get a width and height, and JEI, finding none, laid the Stencil Table out as a
 * shapeless left-to-right row -- blank pattern <em>beside</em> planks, where the recipe actually
 * wants upstream's pattern-<em>above</em>-planks column. A maintainer copying the displayed
 * arrangement into a crafting table therefore got nothing. Subclassing hands every consumer
 * (viewers, the recipe book, the recipe-transfer [+] button) the same shape the matcher uses. Only
 * {@link #getSerializer()} and {@link #assemble} differ from a plain shaped recipe; {@code
 * gametest.RecipeShapeGameTests} keeps display and reality in agreement.
 *
 * <p>{@link #result} duplicates the superclass's own (package-private) result field, purely so
 * {@link #CODEC} has something to read it back from.
 */
public class RetexturedShapedRecipe extends ShapedRecipe {
    public static final MapCodec<RetexturedShapedRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Recipe.CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
            ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(RetexturedShapedRecipe::result),
            Ingredient.CODEC.optionalFieldOf("texture_source").forGetter(RetexturedShapedRecipe::textureSource))
            .apply(instance, RetexturedShapedRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, RetexturedShapedRecipe> STREAM_CODEC = StreamCodec.composite(
            Recipe.CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            CraftingRecipe.CraftingBookInfo.STREAM_CODEC, recipe -> recipe.bookInfo,
            ShapedRecipePattern.STREAM_CODEC, recipe -> recipe.pattern,
            ItemStackTemplate.STREAM_CODEC, RetexturedShapedRecipe::result,
            ByteBufCodecs.optional(Ingredient.CONTENTS_STREAM_CODEC), RetexturedShapedRecipe::textureSource,
            RetexturedShapedRecipe::new);

    private final ItemStackTemplate result;
    /**
     * Which ingredient decides the crafted block's appearance, when "the first block in the grid"
     * isn't it (issue #152). Every M1 table recipe is a pattern over one block, so the default scan
     * is unambiguous there; the Tool Forge's is upstream's {@code BBB / MTM / M M} -- seared bricks,
     * a Tool Station and the metal block that names the forge -- where the first block reached is a
     * seared brick and the one the player wants to see is the metal.
     */
    private final Optional<Ingredient> textureSource;

    public RetexturedShapedRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStackTemplate result) {
        this(group, category, pattern, result, Optional.empty());
    }

    public RetexturedShapedRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern,
            ItemStackTemplate result, Optional<Ingredient> textureSource) {
        this(new Recipe.CommonInfo(true), new CraftingRecipe.CraftingBookInfo(category, group), pattern,
                result, textureSource);
    }

    public RetexturedShapedRecipe(Recipe.CommonInfo commonInfo, CraftingRecipe.CraftingBookInfo bookInfo,
            ShapedRecipePattern pattern, ItemStackTemplate result, Optional<Ingredient> textureSource) {
        super(commonInfo, bookInfo, pattern, result);
        this.result = result;
        this.textureSource = textureSource;
    }

    private ItemStackTemplate result() {
        return result;
    }

    private Optional<Ingredient> textureSource() {
        return textureSource;
    }

    /** The vanilla parent pins its own serializer type; ours encodes this subclass, which is all dispatch needs. */
    @Override
    @SuppressWarnings("unchecked")
    public RecipeSerializer<ShapedRecipe> getSerializer() {
        return (RecipeSerializer<ShapedRecipe>) (RecipeSerializer<?>) ForgeweaveRecipeSerializers.RETEXTURED_SHAPED.get();
    }

    /** Refuses while the result's content family is off (the Drying Rack and {@code gadgets}); see {@link GatedShapedRecipe}. */
    @Override
    public boolean matches(CraftingInput input, Level level) {
        return familyEnabled() && super.matches(input, level);
    }

    /** Whether the result's content family is on; the recipe viewers hide this recipe while it is off. */
    public boolean familyEnabled() {
        return ContentFamilies.itemEnabled(result.item().value());
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        for (int i = 0; i < input.size(); i++) {
            Optional<ItemStack> crafted = textured(input.getItem(i));
            if (crafted.isPresent()) {
                return crafted.get();
            }
        }
        return result.create();
    }

    /**
     * The result as crafting it with {@code ingredient} in the grid would texture it, or empty when
     * that ingredient is not a block (or not the {@link #textureSource}) and so decides nothing.
     */
    private Optional<ItemStack> textured(ItemStack ingredient) {
        if (ingredient.isEmpty() || !(ingredient.getItem() instanceof BlockItem blockItem)) {
            return Optional.empty();
        }
        if (textureSource.isPresent() && !textureSource.get().test(ingredient)) {
            return Optional.empty();
        }
        ItemStack crafted = result.create();
        crafted.set(ForgeweaveDataComponents.TEXTURE.get(), BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()));
        return Optional.of(crafted);
    }

    /**
     * Every result this recipe can actually produce, one per block its texture ingredient accepts
     * -- an oak Stencil Table, a birch one, and so on -- for JEI (maintainer report 2026-09-07: the
     * creative tab lists the tables by wood, JEI keeps those apart by their texture component, and
     * the recipe's own bare result matched none of them, so "R" on any variant found no craft).
     * Falls back to the bare result when no ingredient is a block.
     */
    public List<ItemStack> displayResults() {
        List<ItemStack> results = new ArrayList<>();
        Set<Identifier> seen = new HashSet<>();
        for (Optional<Ingredient> ingredient : getIngredients()) {
            for (Holder<Item> candidate : ingredient.map(i -> i.items().toList()).orElse(List.of())) {
                textured(new ItemStack(candidate)).ifPresent(crafted -> {
                    if (seen.add(crafted.get(ForgeweaveDataComponents.TEXTURE.get()))) {
                        results.add(crafted);
                    }
                });
            }
        }
        return results.isEmpty() ? List.of(result.create()) : results;
    }
}
