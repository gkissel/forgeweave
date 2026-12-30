package dev.gkissel.forgeweave.combat;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import dev.gkissel.forgeweave.entity.ArrowEntity;
import dev.gkissel.forgeweave.entity.ThrownAmmoEntity;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * Sends an arrow back off a raised battlesign (issue #1316), upstream 1.12
 * {@code BattleSign#reflectProjectiles}.
 *
 * <p>An arrow whose hit deals no damage bounces: {@code AbstractArrow#onHitEntity} multiplies its speed
 * by -0.1 after {@code hurt} returns, and {@code ThrownTrident} multiplies its own by -0.01 and marks
 * itself as spent. Either one undoes a reflect made during {@code hurt}. Upstream divided the arrow's
 * speed by -0.1 beforehand to cancel that. Here the impact event is cancelled instead, so the arrow's
 * own hit code never runs: there is no bounce, no spent trident, and no second target for a piercing
 * arrow in the same tick.
 *
 * <p>A trident is the blocker's while it flies back, and its thrower's again once it hits something
 * (follow-up to #1319), so Loyalty brings it home to whoever threw it and only they can pick it up.
 */
public final class ProjectileReflect {

    /** What {@code ThrownTrident#onHitEntity} deals before enchantments. */
    private static final float TRIDENT_DAMAGE = 8.0F;
    /** Who threw a reflected trident, so that it can go back to them once it has hit something. */
    private static final String THROWER = "forgeweave_reflected_thrower";
    /** Set when a reflected trident hits something; {@link #onTridentTick} hands it back a tick later. */
    private static final String LANDED = "forgeweave_reflected_landed";

    /**
     * Registered on the game event bus in {@code Forgeweave}, at the lowest priority so that a mod
     * cancelling the impact first wins. Arrows only, tridents and shuriken included: every other
     * projectile is used up by its hit, in 1.12 as well.
     *
     * <p>The blow still goes through {@code hurt}, where {@link ForgeweaveInnates.Deflect} reflects the
     * arrow and charges the sign, and the other seams (blocking XP, traits) have their say. When no
     * damage event comes of it (a creative player, peaceful difficulty), the arrow is sent back for free.
     */
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow) || !(arrow.level() instanceof ServerLevel level)) {
            return;
        }
        if (!reflect(event, arrow, level) && arrow.getPersistentData().hasUUID(THROWER)) {
            arrow.getPersistentData().putBoolean(LANDED, true);
        }
    }

    /**
     * Registered on the game event bus in {@code Forgeweave}. The tick after a reflected trident hits
     * something, it belongs to its thrower again, before {@code ThrownTrident#tick} reads its owner for
     * Loyalty. While it flies it is the blocker's, so the blow it lands is credited to them.
     */
    public static void onTridentTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ThrownTrident trident) || !trident.getPersistentData().getBoolean(LANDED)) {
            return;
        }
        returnToThrower(trident);
    }

    /** Makes a reflected {@code trident} its thrower's again. Does nothing to one that was never reflected. */
    public static void returnToThrower(ThrownTrident trident) {
        CompoundTag data = trident.getPersistentData();
        if (data.hasUUID(THROWER)) {
            // By UUID, not setOwner: an offline thrower leaves it ownerless, as in vanilla.
            trident.ownerUUID = data.getUUID(THROWER);
            trident.cachedOwner = null;
        }
        data.remove(THROWER);
        data.remove(LANDED);
    }

    /** Whether a battlesign sent {@code projectile} back, so that what it hits now is not its thrower's doing. */
    public static boolean isReflected(Entity projectile) {
        return projectile.getPersistentData().hasUUID(THROWER);
    }

    /** Takes the hit over and sends {@code arrow} back if it struck a raised battlesign it faced. */
    private static boolean reflect(ProjectileImpactEvent event, AbstractArrow arrow, ServerLevel level) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity defender)) {
            return false;
        }
        ForgeweaveInnates.Deflect deflect = raisedSign(defender);
        if (deflect == null || !isFacing(defender, arrow, deflect.minFacing())) {
            return false;
        }
        event.setCanceled(true);
        Vec3 incoming = arrow.getDeltaMovement();
        Entity shooter = arrow.getOwner() == null ? arrow : arrow.getOwner();
        DamageSource source = arrow instanceof ThrownTrident
                ? arrow.damageSources().trident(arrow, shooter)
                : arrow.damageSources().arrow(arrow, shooter);
        defender.hurt(source, damageOf(arrow, level, defender, source));
        if (arrow.getDeltaMovement().equals(incoming)) {
            sendBack(arrow, defender, deflect.speedBonus());
        }
        return true;
    }

    /** The deflecting stance {@code defender} is holding up, or {@code null}. */
    @Nullable
    private static ForgeweaveInnates.Deflect raisedSign(LivingEntity defender) {
        ItemStack used = defender.isUsingItem() ? defender.getUseItem() : ItemStack.EMPTY;
        return used.getItem() instanceof ToolItem tool && !ToolItem.isBroken(used) && tool.innate() != null
                && tool.innate().use() instanceof ForgeweaveInnates.Deflect deflect ? deflect : null;
    }

    /** Upstream's own check: the shot is caught only if the defender was looking at it. */
    static boolean isFacing(LivingEntity defender, Projectile projectile, double minFacing) {
        Vec3 motion = projectile.getDeltaMovement();
        return motion.lengthSqr() >= 1.0E-6 && -defender.getLookAngle().dot(motion.normalize()) >= minFacing;
    }

    /** Off where {@code defender} looks, at its own speed plus {@code speedBonus}, and theirs while it flies. */
    static void sendBack(Projectile projectile, LivingEntity defender, double speedBonus) {
        Vec3 motion = defender.getLookAngle().scale(projectile.getDeltaMovement().length() + speedBonus);
        projectile.setDeltaMovement(motion);
        projectile.setYRot((float) (Mth.atan2(motion.x, motion.z) * Mth.RAD_TO_DEG));
        projectile.setXRot((float) (Mth.atan2(motion.y, motion.horizontalDistance()) * Mth.RAD_TO_DEG));
        projectile.yRotO = projectile.getYRot();
        projectile.xRotO = projectile.getXRot();
        // Makes the tracker send clients the new speed and position this tick (ServerEntity#sendChanges).
        projectile.hasImpulse = true;
        if (projectile instanceof ThrownTrident trident && trident.ownerUUID != null
                && !trident.getPersistentData().hasUUID(THROWER)) {
            trident.getPersistentData().putUUID(THROWER, trident.ownerUUID);
        }
        if (projectile instanceof AbstractArrow arrow) {
            // setOwner makes a mob's arrow collectable once a player owns it, which would turn every
            // reflected drowned trident into a free one. Upstream left the pickup rule alone.
            AbstractArrow.Pickup pickup = arrow.pickup;
            arrow.setOwner(defender);
            arrow.pickup = pickup;
        } else {
            projectile.setOwner(defender);
        }
    }

    /**
     * What the hit would have dealt, which sets the durability cost and the blocking XP: the arithmetic
     * at the top of {@code AbstractArrow#onHitEntity} and {@code ThrownTrident#onHitEntity}.
     */
    private static float damageOf(AbstractArrow arrow, ServerLevel level, LivingEntity target, DamageSource source) {
        ItemStack weapon = arrow.getWeaponItem();
        if (arrow instanceof ThrownToolEntity thrown) {
            return thrown.damageAgainst(level, target, source);
        }
        if (arrow instanceof ThrownTrident) {
            return EnchantmentHelper.modifyDamage(level, weapon, target, source, TRIDENT_DAMAGE);
        }
        if (arrow instanceof ArrowEntity materialArrow) {
            materialArrow.settleBaseDamage();
        } else if (arrow instanceof ThrownAmmoEntity thrown) {
            thrown.settleBaseDamage();
        }
        double base = arrow.getBaseDamage();
        if (weapon != null) {
            base = EnchantmentHelper.modifyDamage(level, weapon, target, source, (float) base);
        }
        int damage = Mth.ceil(Mth.clamp(arrow.getDeltaMovement().length() * base, 0.0, Integer.MAX_VALUE));
        return arrow.isCritArrow()
                ? (float) Math.min((long) damage + arrow.getRandom().nextInt(damage / 2 + 2), Integer.MAX_VALUE)
                : damage;
    }

    private ProjectileReflect() {}
}
