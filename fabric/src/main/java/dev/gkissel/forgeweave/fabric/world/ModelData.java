package dev.gkissel.forgeweave.fabric.world;

import java.util.IdentityHashMap;
import java.util.Map;

import javax.annotation.Nullable;

/** What a block entity tells its block's model. */
public final class ModelData {
    public static final ModelData EMPTY = new ModelData(Map.of());

    private final Map<ModelProperty<?>, Object> values;

    private ModelData(Map<ModelProperty<?>, Object> values) {
        this.values = values;
    }

    public static <T> ModelData of(ModelProperty<T> property, T value) {
        return builder().with(property, value).build();
    }

    public static Builder builder() {
        return new Builder(new IdentityHashMap<>());
    }

    /** Starts from what is here already. */
    public Builder derive() {
        return new Builder(new IdentityHashMap<>(values));
    }

    public boolean has(ModelProperty<?> property) {
        return values.containsKey(property);
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public <T> T get(ModelProperty<T> property) {
        return (T) values.get(property);
    }

    /** Collects values. */
    public static final class Builder {
        private final Map<ModelProperty<?>, Object> values;

        private Builder(Map<ModelProperty<?>, Object> values) {
            this.values = values;
        }

        public <T> Builder with(ModelProperty<T> property, T value) {
            values.put(property, value);
            return this;
        }

        public ModelData build() {
            return new ModelData(values);
        }
    }

    /** Added to {@code BlockAndTintGetter}. */
    public interface Getter {
        default ModelData getModelData(net.minecraft.core.BlockPos pos) {
            return ((net.fabricmc.fabric.api.blockview.v2.FabricBlockView) this).getBlockEntityRenderData(pos)
                    instanceof ModelData data ? data : EMPTY;
        }
    }
}
