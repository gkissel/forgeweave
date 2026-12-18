package dev.gkissel.forgeweave.combat;

import net.minecraft.world.entity.player.Player;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;

/**
 * The spear's innate (issue #1261): a long shaft is weak against someone already inside it, and strong
 * with a run behind it.
 *
 * <ul>
 *   <li>A target closer than {@code closeRange} takes {@code closePenalty} less of the blow. The
 *       distance is eye to nearest point of the hitbox, which is how vanilla measures reach.
 *   <li>A fully charged blow while sprinting, or while riding something that is moving, deals
 *       {@code chargeBonus} more. Sprinting and riding do not add up. Vanilla ends the sprint on a
 *       fully charged hit, so each bonus needs a new run-up.
 * </ul>
 *
 * <p>Players only. A mob's melee range does not read the reach attribute, so a mob holding a spear
 * would always stand inside {@code closeRange} and pay for a reach it never had.
 *
 * @param closeRange blocks, below which the penalty applies
 * @param closePenalty fraction of the blow's original damage lost up close
 * @param chargeBonus fraction of the blow's original damage gained on a charge
 */
public record SpearThrust(double closeRange, float closePenalty, float chargeBonus) implements CombatSeam {

    /** Blocks per tick a mount has to cover for its rider to be charging: 2 blocks per second, a trot. */
    private static final double MOVING_MOUNT = 0.1;

    @Override
    public float preHit(CombatHit hit, float originalDamage, float damage) {
        if (!(hit.attacker() instanceof Player player) || hit.isProjectile()) {
            return damage;
        }
        float result = damage;
        if (hit.target().getBoundingBox().distanceToSqr(player.getEyePosition()) < closeRange * closeRange) {
            result -= originalDamage * closePenalty;
        }
        if (hit.isFullCharge() && isCharging(player)) {
            result += originalDamage * chargeBonus;
        }
        return result;
    }

    private static boolean isCharging(Player player) {
        return player.isSprinting()
                || player.isPassenger() && player.getKnownMovement().horizontalDistance() >= MOVING_MOUNT;
    }
}
