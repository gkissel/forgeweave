package dev.gkissel.forgeweave.fabric.data;

import com.mojang.serialization.MapCodec;

import org.jspecify.annotations.Nullable;

import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.minecraft.resources.RegistryOps;

/** What a data file waits for before it loads. Each one is also a Fabric condition, so Fabric API can ask it. */
public interface ICondition extends ResourceCondition {
    /** Whether the file loads. */
    boolean test(IContext context);

    /** The codec of the condition's own class, one that {@link ForgeweaveFabricConditions} registers. */
    MapCodec<? extends ICondition> codec();

    @Override
    default boolean test(RegistryOps.@Nullable RegistryInfoLookup registries) {
        return test(IContext.EMPTY);
    }

    @Override
    default ResourceConditionType<?> getType() {
        return ForgeweaveFabricConditions.type(codec());
    }

    /** Shared code passes one of these along. None of our conditions reads it. */
    enum IContext {
        EMPTY,
        TAGS_INVALID
    }
}
