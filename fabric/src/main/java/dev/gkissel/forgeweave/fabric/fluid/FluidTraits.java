package dev.gkissel.forgeweave.fabric.fluid;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.pathfinder.PathType;

/** What {@link FluidPropertiesExtension} adds to the game's fluid properties. */
public final class FluidTraits {
    private static final Map<Fluid.Properties, FluidTraits> BY_PROPERTIES = new WeakHashMap<>();

    @Nullable
    String descriptionId;
    boolean canDrown = true;
    int lightEmission;
    /** How mobs treat a path through the fluid. Unset, they treat it like water. */
    PathType pathType = PathType.WATER;
    final Map<SoundAction, SoundEvent> sounds = new HashMap<>();

    static synchronized FluidTraits of(Fluid.Properties properties) {
        return BY_PROPERTIES.computeIfAbsent(properties, key -> new FluidTraits());
    }

    private FluidTraits() {}
}
