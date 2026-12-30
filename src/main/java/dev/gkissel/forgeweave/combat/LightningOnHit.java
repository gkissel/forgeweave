package dev.gkissel.forgeweave.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.trait.TraitFeedback;

/**
 * A landed hit calls down a real lightning bolt on the target -- ADR-0004's M6 on-hit effect library
 * batch (issue #828) {@code lightning_on_hit(condition)}, the reference instance "Thundergod's
 * Wrath": fires only while the wielder is at full health.
 *
 * <p>No fields beyond the strike itself: {@code condition} is {@link HitCondition}/{@link
 * ConditionalSeam}, the same "vs what" lift {@link FlatBonusDamage}'s javadoc explains, so the
 * trait-definition call site is {@code new ConditionalSeam(WIELDER_FULL_HEALTH, 1.0F, new
 * LightningOnHit())}. {@link HitCondition#WIELDER_FULL_HEALTH} is this batch's one new condition
 * constant -- the attacker-side mirror of the existing target-side {@link HitCondition#FULL_HEALTH},
 * needed because the reference instance gates on the <em>wielder's</em> health, not the target's.
 *
 * <p>A real {@link LightningBolt} entity, not a cosmetic-only one: it deals vanilla's own lightning
 * damage and sets the target on fire, same as a natural strike or a trident's channeling enchant.
 * A player's bolt is a {@link CalledBolt}, so what it burns and whom it strikes beside the target is
 * asked for in their name. A non-player attacker (or none) calls a plain one.
 */
public final class LightningOnHit implements CombatSeam {

    @Override
    public void onHit(CombatHit hit, float damageDealt) {
        LivingEntity target = hit.target();
        ServerPlayer caller = hit.attacker() instanceof ServerPlayer player ? player : null;
        LightningBolt bolt = caller != null ? new CalledBolt(hit.level()) : EntityType.LIGHTNING_BOLT.create(hit.level(), EntitySpawnReason.TRIGGERED);
        if (bolt == null) {
            return;
        }
        // The place first: whoever protects it may be asked as soon as the bolt has a cause.
        bolt.snapTo(target.getX(), target.getY(), target.getZ());
        if (caller != null) {
            bolt.setCause(caller);
        }
        hit.level().addFreshEntity(bolt);
        TraitFeedback.fire(this, TraitFeedback.Kind.SHOCK, hit.level(), target);
    }
}
