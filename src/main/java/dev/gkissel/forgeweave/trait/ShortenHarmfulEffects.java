package dev.gkissel.forgeweave.trait;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * Harmful effects run out sooner on whoever wears the piece (issue #1735's {@code waning}). See
 * {@code ForgeweaveTraits#shortenHarmful} for which ones.
 *
 * @param share how much of an effect's time one piece takes off
 */
public record ShortenHarmfulEffects(float share) implements Trait {

    @Override
    public float harmfulEffectCut(ItemStack piece, LivingEntity wearer) {
        return share;
    }
}
