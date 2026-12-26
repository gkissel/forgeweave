package dev.gkissel.forgeweave.caster;

import java.util.List;
import java.util.stream.IntStream;

/**
 * How many of the waiting items an Alloy Caster melts next: as many as it takes to fill the most casts,
 * in the alloy's own ratio, counting what its tanks already hold. Only numbers, no game objects.
 *
 * @param items   how many of each {@link Supply} to melt
 * @param casts   how many casts that is enough for, together with what is held. 0 when the multiblock has
 *                fewer slots than one cast needs items, so that the rest of them has to follow in the next batch
 * @param lacking the index of a fluid there is too little of for a single cast, or -1
 */
public record AlloyPlan(List<Integer> items, int casts, int lacking) {
    /** {@code count} items that each give {@code perItem} of the input fluid numbered {@code fluid}. */
    public record Supply(int fluid, int count, int perItem) {}

    /**
     * One alloy going into one cast.
     *
     * @param ratio     how much of each input fluid one mix takes
     * @param result    how much alloy one mix gives
     * @param perCast   how much alloy one cast takes
     * @param held      how much of each input fluid is there already
     * @param heldAlloy how much of the alloy is there already
     */
    public record Mix(List<Integer> ratio, int result, int perCast, List<Integer> held, int heldAlloy) {
        /** How often the held fluids can be mixed. */
        private long mixable() {
            long mixes = Long.MAX_VALUE;
            for (int fluid = 0; fluid < ratio.size(); fluid++) {
                mixes = Math.min(mixes, held.get(fluid) / ratio.get(fluid));
            }
            return mixes;
        }

        /** How many casts, up to {@code most}, the held fluids fill without a melt. */
        public int casts(int most) {
            return (int) Math.min(most, (heldAlloy + mixable() * result) / perCast);
        }

        /** How often to mix so that there is alloy for {@code casts} casts. */
        public long mixesFor(int casts) {
            long missing = (long) casts * perCast - heldAlloy;
            return missing <= 0 ? 0 : (missing + result - 1) / result;
        }
    }

    /**
     * @param supplies the waiting items, those to use up first in front
     * @param slots    the most items and the most casts one batch may have
     */
    public static AlloyPlan of(Mix mix, List<Supply> supplies, int slots) {
        int fits = 0;
        int tooMany = slots + 1;
        while (tooMany - fits > 1) {
            int casts = (fits + tooMany) / 2;
            AlloyPlan plan = forCasts(mix, supplies, casts);
            if (plan.lacking < 0 && plan.total() <= slots) {
                fits = casts;
            } else {
                tooMany = casts;
            }
        }
        if (fits > 0) {
            return forCasts(mix, supplies, fits);
        }
        AlloyPlan one = forCasts(mix, supplies, 1);
        if (one.lacking >= 0) {
            return one;
        }
        int[] left = {slots};
        List<Integer> part = one.items.stream().map(count -> {
            int taken = Math.min(count, left[0]);
            left[0] -= taken;
            return taken;
        }).toList();
        return new AlloyPlan(part, 0, -1);
    }

    /** The most casts {@code supplies} fill with nothing held, in as many batches as that takes. */
    public static AlloyPlan ofAll(List<Integer> ratio, int result, int perCast, List<Supply> supplies) {
        List<Integer> melted = IntStream.range(0, ratio.size()).mapToObj(fluid -> supplies.stream()
                .filter(supply -> supply.fluid == fluid).mapToInt(supply -> supply.count * supply.perItem).sum()).toList();
        int casts = new Mix(ratio, result, perCast, melted, 0).casts(Integer.MAX_VALUE);
        return forCasts(new Mix(ratio, result, perCast, ratio.stream().map(fluid -> 0).toList(), 0), supplies, Math.max(1, casts));
    }

    /** The index of the first fluid that {@code supplies} are too little of for a single cast, or -1. */
    public static int lacking(Mix mix, List<Supply> supplies) {
        return forCasts(mix, supplies, 1).lacking;
    }

    private static AlloyPlan forCasts(Mix mix, List<Supply> supplies, int casts) {
        long mixes = mix.mixesFor(casts);
        Integer[] items = new Integer[supplies.size()];
        int lacking = -1;
        for (int fluid = 0; fluid < mix.ratio.size(); fluid++) {
            long missing = mixes * mix.ratio.get(fluid) - mix.held.get(fluid);
            for (int index = 0; index < items.length; index++) {
                Supply supply = supplies.get(index);
                if (supply.fluid == fluid) {
                    items[index] = missing <= 0 ? 0 : (int) Math.min(supply.count, (missing + supply.perItem - 1) / supply.perItem);
                    missing -= (long) items[index] * supply.perItem;
                }
            }
            if (missing > 0 && lacking < 0) {
                lacking = fluid;
            }
        }
        return new AlloyPlan(List.of(items), casts, lacking);
    }

    /** How many items this melts. */
    public int total() {
        return items.stream().mapToInt(Integer::intValue).sum();
    }
}
