package dev.gkissel.forgeweave.recipe;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * Gives seared blocks a {@link SearedLook} to keep, or takes any look off them if the recipe names none: one to
 * eight of the same block and one item of the material, in any arrangement. Everything else on the blocks stays,
 * so a tank keeps its fluid. The Standard look only goes on plain blocks, because grout takes the others off.
 *
 * <p>One recipe covers every block of its {@code blocks} ingredient, so a look is one JSON file however
 * many blocks can wear it. While {@code searedLooks} is off no look can be crafted on, but one still comes off.
 */
public class SearedLookRecipe extends CustomRecipe {
    /** How many blocks one piece of the material does: all the crafting grid has room for. */
    public static final int MAX_BLOCKS = 8;

    public static final MapCodec<SearedLookRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.BUILDING).forGetter(SearedLookRecipe::category),
            SearedLook.CODEC.validate(look -> look.kept() ? DataResult.success(look)
                    : DataResult.error(() -> look.getSerializedName() + " is painted by a core, a block cannot keep it"))
                    .optionalFieldOf("look").forGetter(SearedLookRecipe::look),
            Ingredient.CODEC_NONEMPTY.fieldOf("blocks").forGetter(SearedLookRecipe::blocks),
            Ingredient.CODEC_NONEMPTY.fieldOf("material").forGetter(SearedLookRecipe::material))
            .apply(instance, SearedLookRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SearedLookRecipe> STREAM_CODEC = StreamCodec.composite(
            CraftingBookCategory.STREAM_CODEC, SearedLookRecipe::category,
            ByteBufCodecs.optional(NeoForgeStreamCodecs.enumCodec(SearedLook.class)), SearedLookRecipe::look,
            Ingredient.CONTENTS_STREAM_CODEC, SearedLookRecipe::blocks,
            Ingredient.CONTENTS_STREAM_CODEC, SearedLookRecipe::material,
            SearedLookRecipe::new);

    private final Optional<SearedLook> look;
    private final Ingredient blocks;
    private final Ingredient material;

    public SearedLookRecipe(CraftingBookCategory category, Optional<SearedLook> look, Ingredient blocks, Ingredient material) {
        super(category);
        this.look = look;
        this.blocks = blocks;
        this.material = material;
    }

    /** The look this gives, empty if it takes one off. */
    public Optional<SearedLook> look() {
        return look;
    }

    private Ingredient blocks() {
        return blocks;
    }

    public Ingredient material() {
        return material;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return assemble(input);
    }

    private ItemStack assemble(CraftingInput input) {
        if (input.ingredientCount() < 2 || input.ingredientCount() > MAX_BLOCKS + 1) {
            return ItemStack.EMPTY;
        }
        ItemStack block = ItemStack.EMPTY;
        int count = 0;
        boolean paid = false;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) {
                continue;
            }
            if (!paid && material.test(stack)) {
                paid = true;
            } else if (blocks.test(stack) && (count == 0 || ItemStack.isSameItemSameComponents(block, stack))) {
                block = stack;
                count++;
            } else {
                return ItemStack.EMPTY;
            }
        }
        return paid && count > 0 && count <= block.getMaxStackSize() ? changed(block.copyWithCount(count)) : ItemStack.EMPTY;
    }

    /** What this makes of {@code blocks}, or nothing if that would be the same again or a look it may not give. */
    private ItemStack changed(ItemStack blocks) {
        if (look.isEmpty()) {
            return SearedLook.of(blocks) == null ? ItemStack.EMPTY : SearedLook.off(blocks.copy());
        }
        if (!enabled() || !ContentFamilies.itemEnabled(blocks.getItem())
                || look.get() == SearedLook.KEPT_STANDARD && SearedLook.of(blocks) != null) {
            return ItemStack.EMPTY;
        }
        ItemStack made = look.get().on(blocks.copy());
        return ItemStack.isSameItemSameComponents(made, blocks) ? ItemStack.EMPTY : made;
    }

    /** Whether looks can be crafted on right now. */
    public static boolean enabled() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.SEARED_LOOKS);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    /** The recipe as the viewers draw it: the material in the middle of eight blocks. */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> grid = NonNullList.withSize(MAX_BLOCKS + 1, blocks);
        grid.set(MAX_BLOCKS / 2, material);
        return grid;
    }

    /**
     * The blocks a viewer can show going in: the plain ones this changes, or every one with a look if it takes
     * looks off. A switched-off family is left out.
     */
    public List<ItemStack> displayBlocks() {
        return Arrays.stream(blocks.getItems()).filter(ContentFamilies::itemEnabled)
                .flatMap(block -> look.isPresent() ? Stream.of(block)
                        : SearedLook.KEPT.stream().map(kept -> kept.on(block.copy())))
                .filter(block -> !changed(block).isEmpty()).toList();
    }

    /** What comes out for each of {@link #displayBlocks}, in the same order. */
    public List<ItemStack> displayResults() {
        return displayBlocks().stream().map(block -> changed(block.copyWithCount(MAX_BLOCKS))).toList();
    }

    @Override
    public RecipeSerializer<SearedLookRecipe> getSerializer() {
        return ForgeweaveRecipeSerializers.SEARED_LOOK.get();
    }

    /** Serializer for {@link SearedLookRecipe}. */
    public static final class Serializer implements RecipeSerializer<SearedLookRecipe> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public MapCodec<SearedLookRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, SearedLookRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
