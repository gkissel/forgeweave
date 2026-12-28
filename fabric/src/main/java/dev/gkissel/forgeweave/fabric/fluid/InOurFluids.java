package dev.gkissel.forgeweave.fabric.fluid;

import net.minecraft.world.entity.Entity;

import dev.gkissel.forgeweave.fluid.SmelteryFluid;

/** Our fluids move what is in them as water does, on every loader. The game takes a fluid that is not water for lava. */
public final class InOurFluids {
    /** How deep {@code entity} is in the deepest of our fluids, 0 in none. Lava goes before them, so it answers 0 in lava too. */
    public static double depth(Entity entity) {
        double deepest = 0;
        for (var tracker : entity.fluidInteraction.fluidTrackers) {
            if (tracker.height > deepest && tracker.fluidType.value() instanceof SmelteryFluid) {
                deepest = tracker.height;
            }
        }
        return entity.isInLava() ? 0 : deepest;
    }

    private InOurFluids() {}
}
