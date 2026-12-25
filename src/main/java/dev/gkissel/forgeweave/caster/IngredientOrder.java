package dev.gkissel.forgeweave.caster;

import java.util.List;
import java.util.Objects;

import javax.annotation.Nullable;

import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;

/**
 * An order for a Caster from a storage mod that hands over its items and can't tell what it wants for them,
 * unlike {@link PatternOrder}. Like that one it names no type of such a mod.
 *
 * <p>The selected cast decides, and for an Alloy Caster the items decide the alloy, or the picked one if they
 * make several. Behind a Hub the topmost Caster that can make something decides for all of them, or the same
 * items would come out as something else depending on who is busy.
 *
 * @param inputs what the network hands over, one stack for each kind however many there are of it
 */
public record IngredientOrder(List<ItemStack> inputs) {

    /**
     * Gives the whole order to one Caster that can make it, {@code block} itself or one behind a Hub. Returns
     * whether one took it.
     *
     * @param network  who the results are for, see {@link OrderNetworks}
     * @param simulate answers without giving anything. The real thing then goes through in the same tick
     */
    public boolean placeIn(CasterPartBlockEntity block, String network, boolean simulate) {
        CastTarget order = pickFrom(block.casters());
        return order != null && block.offer(caster -> !caster.resultOf(inputs, order).isEmpty()
                && caster.accept(inputs, order, network, simulate), simulate);
    }

    /**
     * The order {@code inputs} are for, or {@code null}. Metals that make an alloy together are for that
     * alloy. While no Alloy Caster is there to make it they are for nobody, and not for an ingot of each.
     */
    @Nullable
    private CastTarget pickFrom(List<CasterBlockEntity> casters) {
        List<CastTarget> picks = casters.stream().map(this::pickFrom).filter(Objects::nonNull).toList();
        if (picks.stream().allMatch(pick -> pick.alloy() == null)) {
            return picks.isEmpty() || CasterRecipes.of(casters.getFirst().getLevel().registryAccess()).makeAnAlloy(inputs)
                    ? null : picks.getFirst();
        }
        return picks.stream().filter(pick -> pick.alloy() != null).findFirst().orElseThrow();
    }

    /**
     * What {@code caster} takes {@code inputs} for, or {@code null}. A full output or a cold smeltery has no
     * say in this, or the next Caster would decide while this one is stuck.
     */
    @Nullable
    private CastTarget pickFrom(CasterBlockEntity caster) {
        CastTarget order = caster.selectedOrder(inputs);
        return caster.yieldOf(inputs, order).isEmpty() ? null : order;
    }
}
