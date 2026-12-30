package dev.gkissel.forgeweave.trait;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments;

/**
 * What {@link ReserveCharge}, {@link HitWave} and {@link MendOtherGear} have saved up, kept on the
 * wielder and not on the tool: swapping weapons gains nothing, and a weapon that leaves the hand loses
 * nothing. Not saved, so a relog starts from empty.
 */
public final class WielderState {

    /** No hit counted yet. {@link #beat} never returns it. */
    private static final long NEVER = Long.MIN_VALUE;

    int charges;
    int chargeProgress;
    long chargeBeat = NEVER;

    int heat;
    long heatBeat = NEVER;
    long heatUntil;
    long nextWave;

    long nextMend;

    static WielderState of(LivingEntity wielder) {
        return wielder.getData(ForgeweaveAttachments.WIELDER_STATE.get());
    }

    /**
     * Tells one swing or one shot from the next, so neither the other targets of a sweep nor the second
     * arrow of a split shot count as another hit. Everything a swing strikes, it strikes in one tick,
     * and the arrows of a shot leave in one tick.
     */
    static long beat(CombatHit hit) {
        long now = hit.level().getGameTime();
        Entity projectile = hit.isProjectile() ? hit.source().getDirectEntity() : null;
        return projectile == null ? now : ~(now - projectile.tickCount);
    }
}
