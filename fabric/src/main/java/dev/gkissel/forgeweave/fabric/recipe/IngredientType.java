package dev.gkissel.forgeweave.fabric.recipe;

import java.util.Objects;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/** How one kind of {@link ICustomIngredient} is read and written. */
public final class IngredientType<T extends ICustomIngredient> {
    private final MapCodec<T> codec;
    private final StreamCodec<RegistryFriendlyByteBuf, T> streamCodec;
    @Nullable
    private Serializer<T> serializer;

    public IngredientType(MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> streamCodec) {
        this.codec = codec;
        this.streamCodec = streamCodec;
    }

    private record Serializer<T extends ICustomIngredient>(ResourceLocation getIdentifier, MapCodec<T> codec,
            StreamCodec<RegistryFriendlyByteBuf, T> getPacketCodec) implements CustomIngredientSerializer<T> {
        @Override
        public MapCodec<T> getCodec(boolean allowEmpty) {
            return codec;
        }
    }

    /** Gives the type its id. The mod's registration calls this once. */
    public void register(ResourceLocation id) {
        serializer = new Serializer<>(id, codec, streamCodec);
        CustomIngredientSerializer.register(serializer);
    }

    CustomIngredientSerializer<T> serializer() {
        return Objects.requireNonNull(serializer, "The ingredient type is not registered");
    }
}
