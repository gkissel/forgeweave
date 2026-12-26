package dev.gkissel.forgeweave.combat;

import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.trait.TraitFeedback;

/**
 * A blow that hits harder and sets its target alight, and burns the hand that swings it (issue #1482).
 *
 * <p>The burn is vanilla's own {@code on_fire} damage: armor doesn't stop it, while Fire Resistance, fire
 * protection and any trait that stops fire do. It is an ordinary {@code hurt}, so one swing through a crowd
 * burns its wielder once, and it is skipped when it would kill.
 *
 * @param damage added to the blow, before armor
 * @param fireSeconds how long the target burns
 * @param selfDamage what each such blow costs its wielder
 */
public record BurningTrade(float damage, int fireSeconds, float selfDamage) implements CombatSeam {

    @Override
    public float preHit(CombatHit hit, float originalDamage, float damage) {
        return damage + this.damage;
    }

    @Override
    public void onHit(CombatHit hit, float damageDealt) {
        hit.target().igniteForSeconds(fireSeconds);
        TraitFeedback.fire(this, TraitFeedback.Kind.BURN, hit.level(), hit.target());
        LivingEntity wielder = hit.attacker();
        if (wielder != null && wielder.getHealth() > selfDamage) {
            wielder.hurt(hit.level().damageSources().onFire(), selfDamage);
        }
    }
}
