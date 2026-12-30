package dev.gkissel.forgeweave.trait;

import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * Part of every blow arrives later (issue #1735's {@code slow_current}). It takes nothing off: the wearer
 * wins time to heal, and {@code combat.DamageDebt} collects the rest.
 *
 * @param share how much of a blow one piece holds back
 * @param ticks how long the part held back takes to arrive in full
 */
public record DelayDamage(float share, int ticks) implements Trait {

    @Override
    public float delayedShare() {
        return share;
    }

    @Override
    public int delayTicks() {
        return ticks;
    }
}
