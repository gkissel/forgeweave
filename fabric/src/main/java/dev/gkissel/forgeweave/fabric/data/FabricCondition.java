package dev.gkissel.forgeweave.fabric.data;

import com.mojang.serialization.MapCodec;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.HolderGetter;

import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;

/**
 * Stands in for NeoForge's {@code ICondition} in the shared sources, so a condition class of ours is one of
 * Fabric's resource conditions here without a second copy of it. None of ours reads the context: the item
 * registry, the mod files and the config are all complete before anything can ask.
 */
public interface FabricCondition extends ResourceCondition {
    boolean test(IContext context);

    MapCodec<? extends FabricCondition> codec();

    @Override
    default boolean test(HolderGetter.@Nullable Provider registries) {
        return test(IContext.EMPTY);
    }

    @Override
    default ResourceConditionType<?> getType() {
        return ForgeweaveFabricConditions.typeOf(codec());
    }

    interface IContext {
        IContext EMPTY = new IContext() {};
    }
}
