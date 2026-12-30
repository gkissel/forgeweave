package dev.gkissel.forgeweave.trait;

import java.util.Comparator;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.combat.Bystanders;
import dev.gkissel.forgeweave.combat.SecondaryDamage;
import dev.gkissel.forgeweave.particle.ForgeweaveParticles;

/**
 * Every full blow heats the metal, and the last one of the count lets the heat out in a wave around the
 * target (issue #1735's {@code fifth_heat}).
 *
 * <p>The wave is the wielder's doing, so it credits them, answers to PvP and loses to armor. It names no
 * weapon, which is what {@code CombatSeams} finds a tool by, so it neither heats the metal again nor
 * runs any other trait, and nothing that raises the blow raises the wave.
 *
 * @param hits how many blows a wave takes, the last one included
 * @param windowTicks how long the heat lasts after the last blow
 * @param cooldownTicks the least time between two waves; the heat waits for it
 * @param damage what each target takes
 * @param radius how far from the target the wave reaches, in blocks
 * @param maxTargets how many it strikes, the target of the blow first and then the nearest
 */
public record HitWave(int hits, int windowTicks, int cooldownTicks, float damage, double radius, int maxTargets)
        implements Trait {

    /** A player's attack that pushes nobody, since the wave has no direction to push in. */
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "heat_wave"));

    @Override
    public void onCombatHit(CombatHit hit, float damageDealt) {
        LivingEntity attacker = hit.attacker();
        if (attacker == null || !hit.isFullCharge()) {
            return;
        }
        WielderState state = WielderState.of(attacker);
        long now = hit.level().getGameTime();
        long beat = WielderState.beat(hit);
        if (state.heatBeat == beat) {
            return;
        }
        state.heatBeat = beat;
        state.heat = Math.min(hits, (now > state.heatUntil ? 0 : state.heat) + 1);
        state.heatUntil = now + windowTicks;
        if (state.heat < hits || now < state.nextWave) {
            glow(hit.level(), hit.target(), state.heat);
            return;
        }
        state.heat = 0;
        state.nextWave = now + cooldownTicks;
        release(hit.level(), attacker, hit.target());
    }

    private void release(ServerLevel level, LivingEntity attacker, LivingEntity target) {
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(radius),
                other -> other != target && other.distanceToSqr(target) <= radius * radius
                        && (Bystanders.isFoe(attacker, other)
                                || other.getType() == target.getType() && !(other instanceof Player)
                                        && Bystanders.canBeHurt(attacker, other)));
        near.sort(Comparator.comparingDouble(other -> other.distanceToSqr(target)));
        near.addFirst(target);
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DAMAGE_TYPE), null, attacker);
        for (LivingEntity struck : near.subList(0, Math.min(maxTargets, near.size()))) {
            SecondaryDamage.deal(struck, source, damage);
        }
        if (!TraitFeedback.resolve(this, TraitFeedback.Kind.BURN).silent()) {
            ForgeweaveParticles.spawnHeatRing(level, target.position(), radius);
            level.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.25F, 1.5F);
            level.playSound(null, target.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.6F, 0.8F);
        }
    }

    /** Embers on the target, one more for each blow of the count. */
    private void glow(ServerLevel level, LivingEntity target, int heat) {
        if (!TraitFeedback.resolve(this, TraitFeedback.Kind.BURN).silent()) {
            level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    heat * 2, target.getBbWidth() * 0.3, 0.2, target.getBbWidth() * 0.3, 0.02);
            level.playSound(null, target.blockPosition(), SoundEvents.LAVA_POP, SoundSource.PLAYERS, 0.4F, 0.6F + heat * 0.2F);
        }
    }
}
