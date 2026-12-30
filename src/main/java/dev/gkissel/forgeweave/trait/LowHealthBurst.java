package dev.gkissel.forgeweave.trait;

import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;

import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.combat.Bystanders;
import dev.gkissel.forgeweave.combat.Refusal;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.particle.ForgeweaveParticles;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments;

/**
 * A blow that leaves the wearer low throws the enemies around them back and sets them on fire (issue
 * #1735's {@code flashpoint}). The set shares one cooldown, which is saved with the wearer: leaving the
 * game does not ready it.
 *
 * @param healthShare the burst answers a blow that leaves less than this share of max health
 * @param radius how far it reaches, in blocks
 * @param fireSeconds how long the enemies burn
 * @param knockback how hard it shoves, in vanilla's knockback units; bosses stay where they are
 * @param cooldownTicks how long it takes to be ready again with 1 piece worn
 * @param cooldownCutTicks how much sooner for every further piece
 */
public record LowHealthBurst(float healthShare, double radius, int fireSeconds, double knockback, int cooldownTicks,
        int cooldownCutTicks) implements Trait {

    @Override
    public void afterHurt(ItemStack piece, ServerLevel level, LivingEntity wearer, DamageSource source) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == wearer
                || wearer.getHealth() >= wearer.getMaxHealth() * healthShare) {
            return;
        }
        long now = level.getGameTime();
        if (now < wearer.getData(ForgeweaveAttachments.BURST_READY_AT.get())) {
            return;
        }
        List<LivingEntity> foes = level.getEntitiesOfClass(LivingEntity.class, wearer.getBoundingBox().inflate(radius),
                other -> other.distanceToSqr(wearer) <= radius * radius && (Bystanders.isFoe(wearer, other)
                        || other == attacker && Bystanders.canBeHurt(wearer, other)));
        if (foes.removeIf(foe -> !Refusal.mayAffect(wearer, foe)) && foes.isEmpty()) {
            return; // stays ready
        }
        wearer.setData(ForgeweaveAttachments.BURST_READY_AT.get(),
                now + Math.max(0, cooldownTicks - cooldownCutTicks * (piecesWorn(wearer) - 1)));
        for (LivingEntity foe : foes) {
            foe.igniteForSeconds(fireSeconds);
            if (!foe.getType().is(Tags.EntityTypes.BOSSES)) {
                foe.knockback(knockback, wearer.getX() - foe.getX(), wearer.getZ() - foe.getZ());
                foe.hurtMarked = true;
            }
        }
        if (!TraitFeedback.resolve(this, TraitFeedback.Kind.BURN).silent()) {
            ForgeweaveParticles.spawnHeatRing(level, wearer.position(), radius);
            level.playSound(null, wearer.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8F, 0.6F);
            level.playSound(null, wearer.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.8F, 0.6F);
        }
    }

    private int piecesWorn(LivingEntity wearer) {
        int worn = 0;
        for (EquipmentSlot slot : ForgeweaveTraits.ARMOR_SLOTS) {
            ItemStack piece = wearer.getItemBySlot(slot);
            worn += !ToolItem.isBroken(piece) && ForgeweaveTraits.has(piece, this) ? 1 : 0;
        }
        return Math.max(1, worn);
    }
}
