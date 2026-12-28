package dev.gkissel.forgeweave.fabric.recipe;

import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * An item with the given components and no others, {@code forgeweave:exact} in a data file. Fabric's
 * {@code fabric:components} lets an item have more than it asks for.
 */
public record ExactIngredient(Ingredient base, DataComponentPatch components) implements ICustomIngredient {
    private static final MapCodec<ExactIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("base").forGetter(ExactIngredient::base),
            DataComponentPatch.CODEC.fieldOf("components").forGetter(ExactIngredient::components)).apply(instance, ExactIngredient::new));
    private static final StreamCodec<RegistryFriendlyByteBuf, ExactIngredient> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, ExactIngredient::base, DataComponentPatch.STREAM_CODEC, ExactIngredient::components,
            ExactIngredient::new);
    public static final IngredientType<ExactIngredient> TYPE = new IngredientType<>(CODEC, STREAM_CODEC);

    @Override
    public boolean test(ItemStack stack) {
        return base.test(stack) && stack.getComponentsPatch().equals(components);
    }

    @Override
    public Stream<ItemStack> getItems() {
        return Stream.of(base.getItems()).map(item -> {
            ItemStack shown = item.copy();
            shown.applyComponents(components);
            return shown;
        });
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return TYPE;
    }
}
