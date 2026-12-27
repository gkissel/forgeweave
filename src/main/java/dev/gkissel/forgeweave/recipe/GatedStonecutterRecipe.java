package dev.gkissel.forgeweave.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.item.SearedLookItem;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * {@link GatedShapedRecipe} for the stonecutter: a vanilla stonecutting recipe that stops matching
 * while its result's content family is off. The {@code borderlessGlass} toggle reaches the borderless
 * clear glasses through it. The JSON is a plain {@code minecraft:stonecutting} body under another type,
 * and the recipe type stays vanilla's, so the stonecutter finds it as usual.
 */
public class GatedStonecutterRecipe extends StonecutterRecipe {

    public GatedStonecutterRecipe(String group, Ingredient ingredient, ItemStack result) {
        super(group, ingredient, result);
    }

    private boolean enabled() {
        return ContentFamilies.itemEnabled(getResultItem(RegistryAccess.EMPTY));
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return enabled() && super.matches(input, level);
    }

    /** A seared block that keeps a look keeps it through the stonecutter; its recipes name plain blocks only. */
    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        ItemStack cut = super.assemble(input, registries);
        SearedLook look = SearedLook.of(input.item());
        return look != null && cut.getItem() instanceof SearedLookItem ? look.on(cut) : cut;
    }

    /**
     * An ingredient nothing satisfies while the family is off. Create's Mechanical Saw cuts
     * stonecutting recipes too, and tests the first ingredient without ever calling {@link #matches}.
     */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        return enabled() ? super.getIngredients() : NonNullList.of(Ingredient.EMPTY, Ingredient.EMPTY);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeweaveRecipeSerializers.GATED_STONECUTTING.get();
    }

    /** Serializer for {@link GatedStonecutterRecipe}. */
    public static final class Serializer extends SingleItemRecipe.Serializer<GatedStonecutterRecipe> {
        public static final Serializer INSTANCE = new Serializer();

        private Serializer() {
            super(GatedStonecutterRecipe::new);
        }
    }
}
