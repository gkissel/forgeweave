package dev.gkissel.forgeweave.caster;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.CasterBlockEntity;

/**
 * An order for a Caster from a storage mod that hands over its items but not what it wants for them, unlike
 * {@link PatternOrder}. Like that one it names no type of such a mod.
 *
 * <p>If the items make something with one cast on the rack only, that cast it is. If several would do, the
 * default cast decides, and the picked alloy does the same between alloys. That may not be what the
 * network waits for, which nothing here can tell.
 *
 * @param inputs what the network hands over, one stack for each kind however many there are of it
 */
public record IngredientOrder(List<ItemStack> inputs) {

    /**
     * Gives the whole order to the first of {@code casters} that can make it. Returns whether one did.
     *
     * @param simulate answers without giving anything. The real thing then goes through in the same tick
     */
    public boolean placeIn(List<? extends CasterBlockEntity> casters, boolean simulate) {
        for (CasterBlockEntity caster : casters) {
            CastTarget order = pickFrom(caster);
            if (order != null && !caster.resultOf(inputs, order).isEmpty()
                    && caster.accept(inputs, order, order.alloy(), simulate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The order {@code inputs} are for, or {@code null}. A full output or a cold smeltery has no say in this,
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
