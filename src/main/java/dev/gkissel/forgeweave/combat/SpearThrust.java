package dev.gkissel.forgeweave.combat;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import net.minecraft.world.entity.player.Player;

/**
 * What a spear loses up close (issue #1261). Vanilla's own spear cannot touch anything within 2 blocks of
 * its holder. Ours always connects (maintainer decision), and a target that close takes
 * {@code closePenalty} less of the blow instead, stab and charge alike.
 *
 * <p>The distance is eye to nearest point of the hitbox, which is how vanilla measures reach. It is a seam
 * rather than a factor inside {@link SpearAttack} so a hit that reaches the spear another way, Better
 * Combat's swings for one, pays for it too.
 *
 * <p>Players only. A mob's melee range does not read the reach attribute, so a mob holding a spear would
 * always stand inside {@code closeRange} and pay for a reach it never had.
 *
 * @param closeRange blocks, below which the penalty applies
 * @param closePenalty fraction of the blow's original damage lost up close
 */
public record SpearThrust(double closeRange, float closePenalty) implements CombatSeam {

    @Override
    public float preHit(CombatHit hit, float originalDamage, float damage) {
        if (!(hit.attacker() instanceof Player player) || hit.isProjectile()) {
            return damage;
        }
        boolean close = hit.target().getBoundingBox().distanceToSqr(player.getEyePosition()) < closeRange * closeRange;
        return close ? damage - originalDamage * closePenalty : damage;
    }
}
