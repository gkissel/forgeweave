package dev.gkissel.forgeweave.block;

import javax.annotation.Nullable;

import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * A multiblock that can heat something: the smeltery cores and the seared furnace. Both answer the
 * same question for whatever melts or cooks on their fuel, one melt tick at a time.
 */
public interface MeltHeat {
    /**
     * What one melt tick is worth right now, lighting the next burn if none is under way. When the
     * heat on offer is below {@code needed}, answers a {@link Step#isCold() cold} step and lights
     * nothing.
     *
     * <p>The caller owes a {@link Step#burn()} for every step it actually spends on heating.
     *
     * @param needed the working heat wanted, on the scale of {@link Step#heat()}
     */
    Step heatStep(int needed);

    /**
     * One melt tick's worth of heat.
     *
     * @param heat     the working heat: the fuel's temperature above {@link MeltingRecipe#AMBIENT_TEMPERATURE},
     *                 or 0 with no fuel at all
     * @param progress how much progress the tick adds to whatever is heating
     * @param charge   takes one burn tick from the fuel, or one tick's energy from an energized tank;
     *                 {@code null} on a cold step
     */
    record Step(int heat, int progress, @Nullable Runnable charge) {
        /** A step that heats nothing, because {@code offered} is all the heat there is. */
        static Step cold(int offered) {
            return new Step(Math.max(0, offered), 0, null);
        }

        public boolean isCold() {
            return charge == null;
        }

        /** Pays for this tick. */
        public void burn() {
            if (charge != null) {
                charge.run();
            }
        }
    }
}
