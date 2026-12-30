package dev.gkissel.forgeweave.fabric.world;

import java.util.Map;

import javax.annotation.Nullable;

/** What a block entity tells its block's model. */
public record ModelData(Map<ModelProperty<?>, Object> values) {
    public static final ModelData EMPTY = new ModelData(Map.of());

    public static <T> ModelData of(ModelProperty<T> property, T value) {
        return new ModelData(Map.of(property, value));
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public <T> T get(ModelProperty<T> property) {
        return (T) values.get(property);
    }

    /** Added to {@code BlockAndTintGetter}. */
    public interface Getter {
        default ModelData getModelData(net.minecraft.core.BlockPos pos) {
            return ((net.fabricmc.fabric.api.blockgetter.v2.FabricBlockGetter) this).getBlockEntityRenderData(pos)
                    instanceof ModelData data ? data : EMPTY;
        }
    }
}
