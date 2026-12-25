package dev.gkissel.forgeweave.caster;

import java.util.List;
import java.util.Objects;

import javax.annotation.Nullable;

import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;

/**
 * An order for a Caster from a storage mod that hands over its items but not what it wants for them, unlike
 * {@link PatternOrder}. Like that one it names no type of such a mod.
 *
 * <p>If the items make something with one cast on the rack only, that cast it is. If several would do, the
 * default cast decides, and the picked alloy does the same between alloys. That may not be what the
 * network waits for, which nothing here can tell.
 *
 * <p>Behind a Hub, Casters may answer that differently. Then the topmost one decides for all of them, or the
 * same pattern would come out as something else depending on who is busy.
 *
 * @param inputs what the network hands over, one stack for each kind however many there are of it
 */
public record IngredientOrder(List<ItemStack> inputs) {

    /**
     * Gives the whole order to one Caster that can make it, {@code block} itself or one behind a Hub. Returns
     * whether one took it.
     *
     * @param simulate answers without giving anything. The real thing then goes through in the same tick
     */
    public boolean placeIn(CasterPartBlockEntity block, boolean simulate) {
        CastTarget order = pickFrom(block.casters());
        return order != null && block.offer(caster -> !caster.resultOf(inputs, order).isEmpty()
                && caster.accept(inputs, order, order.alloy(), simulate), simulate);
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
     * What {@code caster} takes {@code inputs} for, or {@code null}. A full output or a cold smeltery has no say in this,
     * or it could rule out one of two casts and send the items to the other.
     */
    @Nullable
    private CastTarget pickFrom(CasterBlockEntity caster) {
        List<CastTarget> fitting = caster.ordersFor(inputs).stream()
                .filter(order -> !caster.yieldOf(inputs, order).isEmpty()).toList();
        CastTarget byDefault = caster.defaultOrder();
        if (fitting.stream().map(CastTarget::alloy).distinct().count() > 1) {
            fitting = fitting.stream().filter(order -> order.alloy().equals(byDefault.alloy())).toList();
        }
        if (fitting.size() > 1) {
            fitting = fitting.stream().filter(order -> order.withAlloy(null).equals(byDefault.withAlloy(null))).toList();
        }
        return fitting.size() == 1 ? fitting.getFirst() : null;
    }
}
