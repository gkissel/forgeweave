package dev.gkissel.forgeweave.recipe;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * One Drying Rack row: an item hung on the rack turns into {@link #result} after {@link #time}
 * ticks. Upstream 1.12 keeps these in {@code TinkerRegistry.registerDryingRecipe} calls
 * ({@code TinkerGadgets#registerDrying}); here they are ordinary datapack recipes under
 * {@code data/<namespace>/recipe/}, so a pack can add or remove rows without code.
 *
 * <pre>
 * {"type": "forgeweave:drying", "input": {"item": "minecraft:beef"},
 *  "result": {"id": "forgeweave:beef_jerky"}, "time": 6000}
 * </pre>
 *
 * <p>{@code leather_toggle} marks the cooked-meat-to-leather rows upstream only registers while
 * its {@code addLeatherDryingRecipe} option is on. It is read at match time, the same as
 * {@link ForgeweaveConfig#ADD_FLINT_RECIPE}, so flipping it needs no reload.
 */
public record DryingRecipe(Ingredient input, ItemStack result, int time, boolean leatherToggle)
        implements Recipe<SingleRecipeInput> {

    public static final MapCodec<DryingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("input").forGetter(DryingRecipe::input),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(DryingRecipe::result),
            ExtraCodecs.POSITIVE_INT.fieldOf("time").forGetter(DryingRecipe::time),
            Codec.BOOL.optionalFieldOf("leather_toggle", false).forGetter(DryingRecipe::leatherToggle))
            .apply(instance, DryingRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, DryingRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, DryingRecipe::input,
            ItemStack.STREAM_CODEC, DryingRecipe::result,
            ByteBufCodecs.VAR_INT, DryingRecipe::time,
            ByteBufCodecs.BOOL, DryingRecipe::leatherToggle,
            DryingRecipe::new);

    /** Whether this row is live: always, unless it is a leather row and the leather option is off. */
    public boolean enabled() {
        return !leatherToggle || ForgeweaveConfig.enabled(ForgeweaveConfig.LEATHER_DRYING_RECIPE);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return enabled() && this.input.test(input.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    /** Keeps the vanilla recipe book from looking for a category it has none of. */
    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeweaveRecipeSerializers.DRYING.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ForgeweaveRecipeSerializers.DRYING_TYPE.get();
    }

    /** The row {@code stack} dries by, if any. */
    public static Optional<RecipeHolder<DryingRecipe>> find(Level level, ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        return level.getRecipeManager().getRecipeFor(ForgeweaveRecipeSerializers.DRYING_TYPE.get(),
                new SingleRecipeInput(stack), level);
    }

    /** Serializer for {@link DryingRecipe}. */
    public static final class Serializer implements RecipeSerializer<DryingRecipe> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public MapCodec<DryingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, DryingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
