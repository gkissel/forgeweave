package dev.gkissel.forgeweave.combat;

import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;

/**
 * The trident's blows (issue #1326), jab and throw alike: harder when either side stands in water or rain,
 * once however wet both are, and a jab a little weaker right in front of its holder.
 *
 * @param close what the jab loses up close
 * @param wetBonus fraction of the blow's original damage added when wet
 */
public record Tidal(SpearThrust close, float wetBonus) implements CombatSeam {

    @Override
    public float preHit(CombatHit hit, float originalDamage, float damage) {
        // A dash hits whatever it touches, so there is no distance to keep.
        boolean dashing = hit.attacker() != null && hit.attacker().isAutoSpinAttack();
        float jab = dashing ? damage : close.preHit(hit, originalDamage, damage);
        return isWet(hit.attacker()) || isWet(hit.target()) ? jab + originalDamage * wetBonus : jab;
    }

    private static boolean isWet(LivingEntity entity) {
        return entity != null && entity.isInWaterOrRain();
    }
}
