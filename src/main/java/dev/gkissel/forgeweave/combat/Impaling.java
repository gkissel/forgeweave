package dev.gkissel.forgeweave.combat;

import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;

/**
 * The Impaling modifier (issue #1326): a throw deals more the farther it flew, up to {@link #FULL_RANGE}
 * blocks. A target in water counts as at least {@link #WATER_RANGE} away, so it helps where there is no room
 * for a long throw. A jab gets nothing, and neither does a throw that a battlesign sent back.
 *
 * @param bonus damage added at full range
 */
public record Impaling(float bonus) implements CombatSeam {

    public static final float FULL_RANGE = 64.0F;
    public static final float WATER_RANGE = 32.0F;

    @Override
    public float preHit(CombatHit hit, float originalDamage, float damage) {
        return hit.source().getDirectEntity() instanceof ThrownToolEntity thrown && !ProjectileReflect.isReflected(thrown)
                ? damage + bonus * reach(thrown, hit.target()) : damage;
    }

    /** 0 right in front of the thrower, 1 at full range and beyond. */
    private static float reach(ThrownToolEntity thrown, LivingEntity target) {
        float flown = (float) thrown.origin().distanceTo(target.position());
        return Math.min(1.0F, (target.isInWater() ? Math.max(flown, WATER_RANGE) : flown) / FULL_RANGE);
    }
}
