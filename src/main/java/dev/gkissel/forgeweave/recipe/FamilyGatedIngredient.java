package dev.gkissel.forgeweave.recipe;

import java.util.stream.Stream;

import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplay;

import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * {@code base}, except that no stack passes while the content family of {@code product} is off. The
 * toggle is read on every test and is synced to clients, so both sides of an open stonecutter list the
 * same recipes. {@link GatedStonecutterRecipe} builds these in code; no shipped JSON names the type.
 */
public record FamilyGatedIngredient(Ingredient base, Holder<Item> product) implements ICustomIngredient {

    public static final IngredientType<FamilyGatedIngredient> TYPE = new IngredientType<>(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Ingredient.CODEC.fieldOf("base").forGetter(FamilyGatedIngredient::base),
                    Item.CODEC.fieldOf("product").forGetter(FamilyGatedIngredient::product))
                    .apply(instance, FamilyGatedIngredient::new)),
            StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, FamilyGatedIngredient::base,
                    Item.STREAM_CODEC, FamilyGatedIngredient::product,
                    FamilyGatedIngredient::new));

    @Override
    public boolean test(ItemStack stack) {
        return ContentFamilies.itemEnabled(product.value()) && base.test(stack);
    }

    /** Everything it can ever accept, toggle aside: NeoForge caches this list. */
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
        return ForgeweaveRecipeSerializers.FAMILY_GATED_INGREDIENT.get();
    }

    @Override
    public SlotDisplay display() {
        return base.display();
    }
}
