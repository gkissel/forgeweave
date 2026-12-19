package dev.gkissel.forgeweave.combat;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.item.SpearItem;

import javax.annotation.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

/**
 * What a spear loses up close (issue #1261). Vanilla's own spear cannot touch anything within 2 blocks of
 * its holder. Ours always connects (maintainer decision), and a target that close takes
 * {@code closePenalty} less of the blow instead, stab and charge alike.
 *
 * <p>The distance is eye to nearest point of the hitbox, which is how vanilla measures reach. It is a seam
 * so that every blow pays for it, however it reached the spear.
 *
 * <p>Two more things vanilla's spear components have no field for are here as well. A charge deals what
 * modifiers and traits add to the spear's attack stat on top of its speed, and neither attack touches the
 * holder's own pets or the mobs on their team: a spear goes through everybody in line, so it cannot be
 * aimed around them. Players on a team are vanilla's own business, through friendly fire.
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
        boolean charging = player.isUsingItem() && player.getUseItem() == hit.weapon();
        float bonus = charging && hit.weapon().getItem() instanceof SpearItem spear
                ? spear.bonusDamage(hit.weapon()) : 0.0F;
        boolean close = hit.target().getBoundingBox().distanceToSqr(player.getEyePosition()) < closeRange * closeRange;
        return damage + bonus - (close ? (originalDamage + bonus) * closePenalty : 0.0F);
    }

    private static boolean spares(Player player, Entity target) {
        return !(target instanceof Player) && target.isAlliedTo(player);
    }

    /** Whom {@link #spareFromStab} has just spared, until the shove that follows, and when. */
    @Nullable
    private static LivingEntity spared;
    private static long sparedAt;

    /** Registered on the game event bus in {@code Forgeweave}, like the two below, ahead of {@link CombatSeams}. */
    public static void spareFromStab(LivingIncomingDamageEvent event) {
        ItemStack weapon = event.getSource().getWeaponItem();
        if (weapon != null && weapon.getItem() instanceof SpearItem
                && event.getSource().getEntity() instanceof Player player && spares(player, event.getEntity())) {
            event.setCanceled(true);
            spared = event.getEntity();
            sparedAt = player.level().getGameTime();
        }
    }

    /** A stab shoves even a target it did not hurt, right after. */
    public static void spareFromShove(LivingKnockBackEvent event) {
        if (event.getEntity() == spared) {
            event.setCanceled(sparedAt == event.getEntity().level().getGameTime());
            spared = null;
        }
    }

    /**
     * A charge can also unseat, so its targets are not touched at all: marked as stabbed a moment ago, which
     * vanilla leaves alone. This event comes before every tick of the charge.
     */
    public static void spareFromCharge(LivingEntityUseItemEvent.Tick event) {
        if (event.getItem().getItem() instanceof SpearItem && event.getEntity() instanceof ServerPlayer player) {
            double reach = player.getAttackRangeWith(event.getItem()).effectiveMaxRange(player)
                    + player.getKnownMovement().length() + 1.0;
            player.level().getEntities(player, player.getBoundingBox().inflate(reach), target -> spares(player, target))
                    .forEach(player::rememberStabbedEntity);
        }
    }
}
