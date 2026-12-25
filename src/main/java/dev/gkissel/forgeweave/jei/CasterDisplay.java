package dev.gkissel.forgeweave.jei;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * One page of a Caster (issue #986): items go in, casts come out and the metal is only a step between.
 * Neither the melting and alloying pages nor the casting pages say how many of one make how many of the
 * other, and an autocrafting pattern needs exactly that.
 *
 * <p>The counts are the smallest whole ones without a drop left over, worked out of the melting, alloy
 * and casting recipes. An ore gives more under a better core, so its counts depend on {@link SmelteryCore}.
 *
 * @see CasterPage how both viewers draw it
 */
public final class CasterDisplay {
    /** A seared Caster's page has one input, an Alloy Caster's one for each fluid of the alloy. */
    record Input(List<ItemStack> items, MeltingRecipe melting) {
        int perItem(SmelteryCore core) {
            return SmelteryControllerBlockEntity.meltAmount(melting, core.yieldMultiplier());
        }

        boolean scalesWithCore() {
            return melting.ore() || melting.processedOre();
        }
    }

    /** How many of each input turn into what under one core, and the mB of each input's fluid on the way. */
    public record Counts(List<Integer> inputCounts, List<Integer> fluidAmounts, List<ItemStack> outputs) {
        /** Of the first input. */
        public int inputCount() {
            return inputCounts.getFirst();
        }

        /** Of the first input's fluid. */
        public int fluidAmount() {
            return fluidAmounts.getFirst();
        }
    }

    private final List<Input> inputs;
    /** For the metal or the alloy, and after it for the byproduct if there is one. */
    private final List<CastingRecipe> castings;
    /** {@code null} on a seared Caster's page. */
    @Nullable
    private final AlloyRecipe alloy;

    CasterDisplay(List<ItemStack> items, MeltingRecipe melting, List<CastingRecipe> castings) {
        this.inputs = List.of(new Input(items, melting));
        this.castings = castings;
        this.alloy = null;
    }

    /** @param inputs one for each fluid of {@code alloy}, in its order and none with a byproduct */
    CasterDisplay(List<Input> inputs, AlloyRecipe alloy, CastingRecipe casting) {
        this.inputs = inputs;
        this.castings = List.of(casting);
        this.alloy = alloy;
    }

    /** The items that melt into the first fluid, one of each. */
    public List<ItemStack> inputs() {
        return inputs(0);
    }

    /** The items that melt into fluid {@code index}, one of each. */
    public List<ItemStack> inputs(int index) {
        return inputs.get(index).items();
    }

    public int inputSlots() {
        return inputs.size();
    }

    public Fluid fluid(int index) {
        return inputs.get(index).melting().fluid();
    }

    /** What the page's alloy is made of and becomes, or {@code null} without one. */
    @Nullable
    public AlloyRecipe alloy() {
        return alloy;
    }

    public CastingRecipe casting() {
        return castings.getFirst();
    }

    /** Whether it is cast in the Caster's own basin and so needs no cast. */
    public boolean usesBasin() {
        return casting().station() == CastingRecipe.Station.BASIN;
    }

    /**
     * Whether {@code item} is a metal or gem as it is stored: an ingot, a nugget, a block, a gem or a dust. Everything
     * else that melts into one was made of it, like a door or a shield.
     */
    public static boolean isRefined(ItemStack item) {
        return CasterRows.isPlain(item) || CasterRows.is(item, CasterRows.DUSTS);
    }

    /** Whether a better core gives more. */
    public boolean scalesWithCore() {
        return inputs.stream().anyMatch(Input::scalesWithCore);
    }

    public Counts counts(SmelteryCore core) {
        long[] counts = alloy == null ? meltCounts(core) : alloyCounts(core);
        List<Integer> fluids = IntStream.range(0, inputs.size())
                .mapToObj(index -> Math.toIntExact(counts[index] * inputs.get(index).perItem(core))).toList();
        List<ItemStack> outputs = new ArrayList<>();
        for (int index = 0; index < castings.size(); index++) {
            long amount = alloy != null ? alloy.result().getAmount() * (fluids.getFirst() / alloy.inputs().getFirst().getAmount())
                    : index == 0 ? fluids.getFirst() : counts[0] * inputs.getFirst().melting().byproduct().orElseThrow().amount();
            ItemStack result = castings.get(index).result();
            outputs.add(result.copyWithCount(Math.toIntExact(result.getCount() * (amount / castings.get(index).amount()))));
        }
        return new Counts(IntStream.range(0, inputs.size()).mapToObj(index -> Math.toIntExact(counts[index])).toList(), fluids, outputs);
    }

    /** The fewest items whose metal, and byproduct, fills whole casts. */
    private long[] meltCounts(SmelteryCore core) {
        Input input = inputs.getFirst();
        long items = timesInto(input.perItem(core), castings.getFirst().amount());
        if (castings.size() > 1) {
            items = lcm(items, timesInto(input.melting().byproduct().orElseThrow().amount(), castings.get(1).amount()));
        }
        return new long[] {items};
    }

    /** The fewest mixes that take whole items and fill whole casts, as items. */
    private long[] alloyCounts(SmelteryCore core) {
        long mixes = timesInto(alloy.result().getAmount(), casting().amount());
        for (int index = 0; index < inputs.size(); index++) {
            mixes = lcm(mixes, timesInto(alloy.inputs().get(index).getAmount(), inputs.get(index).perItem(core)));
        }
        long[] counts = new long[inputs.size()];
        for (int index = 0; index < counts.length; index++) {
            counts[index] = mixes * alloy.inputs().get(index).getAmount() / inputs.get(index).perItem(core);
        }
        return counts;
    }

    /** How many {@code amount}s it takes to fill a whole number of {@code unit}s. */
    private static long timesInto(long amount, long unit) {
        return unit / gcd(amount, unit);
    }

    private static long lcm(long one, long other) {
        return Math.multiplyExact(one / gcd(one, other), other);
    }

    private static long gcd(long one, long other) {
        return other == 0 ? one : gcd(other, one % other);
    }

    /** What the core multiplies the ore on this page by, such as "1.5". */
    public String multiplier(SmelteryCore core) {
        Input ore = inputs.stream().filter(Input::scalesWithCore).findFirst().orElse(inputs.getFirst());
        return new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT))
                .format((double) ore.perItem(core) / ore.melting().amount());
    }

    /** The fluid of input {@code index} as it goes into the casts. */
    FluidStack fluidStack(int index, Counts counts) {
        return new FluidStack(fluid(index), counts.fluidAmounts().get(index));
    }
}
