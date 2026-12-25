package dev.gkissel.forgeweave.jei;

import java.math.BigInteger;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * One page of the seared Caster (issue #986): items go in, casts come out and the metal is only a step
 * between. Neither the melting pages nor the casting pages say how many of one make how many of the
 * other, and an autocrafting pattern needs exactly that.
 *
 * <p>The counts are the smallest whole ones without a drop left over, worked out of the melting and the
 * casting recipe. An ore gives more under a better core, so its counts depend on {@link SmelteryCore}.
 *
 * @see CasterPage how both viewers draw it
 */
public final class CasterDisplay {
    /** What {@link #inputCount} of an item turn into under one core. */
    public record Counts(int inputCount, int fluidAmount, List<ItemStack> outputs) {}

    private final List<ItemStack> inputs;
    private final MeltingRecipe melting;
    /** For the metal, and after it for the byproduct if there is one. */
    private final List<CastingRecipe> castings;

    CasterDisplay(List<ItemStack> inputs, MeltingRecipe melting, List<CastingRecipe> castings) {
        this.inputs = inputs;
        this.melting = melting;
        this.castings = castings;
    }

    /** The items that melt into this, one of each. */
    public List<ItemStack> inputs() {
        return inputs;
    }

    public Fluid fluid() {
        return melting.fluid();
    }

    public CastingRecipe casting() {
        return castings.getFirst();
    }

    /** Whether it is cast in the Caster's own basin and so needs no cast. */
    public boolean usesBasin() {
        return casting().station() == CastingRecipe.Station.BASIN;
    }

    /** Whether a better core gives more. */
    public boolean scalesWithCore() {
        return melting.ore() || melting.processedOre();
    }

    public Counts counts(SmelteryCore core) {
        List<Integer> amounts = new ArrayList<>(List.of(perItem(core)));
        melting.byproduct().ifPresent(byproduct -> amounts.add(byproduct.amount()));
        BigInteger items = BigInteger.ONE;
        for (int index = 0; index < amounts.size(); index++) {
            BigInteger cast = BigInteger.valueOf(castings.get(index).amount());
            BigInteger needed = cast.divide(cast.gcd(BigInteger.valueOf(amounts.get(index))));
            items = items.multiply(needed).divide(items.gcd(needed));
        }
        int count = items.intValueExact();
        List<ItemStack> outputs = new ArrayList<>();
        for (int index = 0; index < amounts.size(); index++) {
            ItemStack result = castings.get(index).result();
            outputs.add(result.copyWithCount(result.getCount() * (count * amounts.get(index) / castings.get(index).amount())));
        }
        return new Counts(count, count * amounts.getFirst(), outputs);
    }

    /** What the core multiplies this ore by, such as "1.5". */
    public String multiplier(SmelteryCore core) {
        return new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT))
                .format((double) perItem(core) / melting.amount());
    }

    private int perItem(SmelteryCore core) {
        return SmelteryControllerBlockEntity.meltAmount(melting, core.yieldMultiplier());
    }
}
