package dev.gkissel.forgeweave.fabric.recipe;

import java.util.List;
import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * An ingredient that takes whatever any of its children take, {@code forgeweave:any} in a data file. Fabric's
 * {@code fabric:any} does the same but does not say what its children are.
 */
public record CompoundIngredient(List<Ingredient> children) implements ICustomIngredient {
    private static final MapCodec<CompoundIngredient> CODEC =
            Ingredient.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("ingredients").xmap(CompoundIngredient::new, CompoundIngredient::children);
    private static final StreamCodec<RegistryFriendlyByteBuf, CompoundIngredient> STREAM_CODEC =
            Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()).map(CompoundIngredient::new, CompoundIngredient::children);
    public static final IngredientType<CompoundIngredient> TYPE = new IngredientType<>(CODEC, STREAM_CODEC);

    @Override
    public boolean test(ItemStack stack) {
        return children.stream().anyMatch(child -> child.test(stack));
    }

    @Override
    @SuppressWarnings("deprecation")
    public Stream<Holder<Item>> items() {
        return children.stream().flatMap(Ingredient::items).distinct();
    }

    @Override
    public boolean isSimple() {
        return children.stream().noneMatch(Ingredient::requiresTesting);
    }

    @Override
    public IngredientType<?> getType() {
        return TYPE;
    }
}
