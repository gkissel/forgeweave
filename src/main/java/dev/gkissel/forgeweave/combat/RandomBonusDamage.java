package dev.gkissel.forgeweave.combat;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;

/**
 * A hit deals {@code base} extra flat damage plus a fresh {@code [0, range)} roll. Upstream 1.12's
 * hammer is the first consumer: {@code Hammer#dealDamage}'s {@code damage += 3 + TConstruct.random
 * .nextInt(4)} against the undead (parity audit T35, issue #466), gated the same way
 * {@link FlatBonusDamage} is gated for a conditional bonus, through {@link ConditionalSeam}/
 * {@link HitCondition} rather than a predicate of its own. ADR-0004 M6 library shape: two numbers,
 * nothing else. A record since issue #1482, whose Unstable Edge is the datapack's {@code
 * random_bonus_damage}; a negative {@code base} never takes a hit below zero.
 */
public record RandomBonusDamage(float base, int range) implements CombatSeam {

    @Override
    public float preHit(CombatHit hit, float originalDamage, float damage) {
        return Math.max(0.0F, damage + base + hit.level().getRandom().nextInt(range));
    }
}
