package dev.gkissel.forgeweave.trait;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * Cuts the part of a blow above a share of the wearer's max health (issue #1735's {@code unbowed}). One
 * piece takes the edge off a huge blow, and a full set stops it at the share.
 *
 * @param healthShare the share of max health a blow may take before the cut starts
 * @param cut how much of the rest one piece takes off
 */
public record CapBlow(float healthShare, float cut) implements Trait {

    @Override
    public float settledDamage(ItemStack piece, LivingEntity wearer, DamageSource source, float settled, float damage) {
        return damage - Math.max(0.0F, settled - wearer.getMaxHealth() * healthShare) * cut;
    }
}
