package dev.gkissel.forgeweave.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A thrown throwing axe (issue #1499). It is heavier than an arrow and turns end over end. A tool holds so few
 * of them that a hit does not use one up: it drops where it struck, as a trident does, and lies there for five
 * minutes.
 */
public class FranciscaEntity extends ThrownAmmoEntity {

    private static final String SPENT = "forgeweave:spent";
    private static final double GRAVITY = 0.08;
    /** Vanilla counts a minute on the ground, and this makes it count every fifth tick for one that can be picked up. */
    private static final int DESPAWN_SLOWDOWN = 5;
    /** A full turn in half a second. */
    private static final float DEGREES_PER_TICK = 36.0F;

    /** Whether it has struck something, and hurts nobody any more. */
    private boolean spent;
    private int groundTicks;
    private int spinTicks;

    public FranciscaEntity(EntityType<? extends FranciscaEntity> type, Level level) {
        super(type, level);
    }

    public FranciscaEntity(Level level, LivingEntity owner, ItemStack stack) {
        super(ForgeweaveEntities.FRANCISCA.get(), level, owner, stack);
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    /** Public so that a test can ask. */
    @Override
    public boolean canHitEntity(Entity target) {
        return !spent && super.canHitEntity(target);
    }

    /** Vanilla's trident hit with this weapon's own damage. An arrow's would take it out of the world. */
    @Override
    public void onHitEntity(EntityHitResult result) {
        spent = true;
        settleBaseDamage(); // Shieldbreaker reads it
        if (level() instanceof ServerLevel level) {
            Entity target = result.getEntity();
            Entity owner = getOwner();
            DamageSource source = damageSources().arrow(this, owner == null ? this : owner);
            if (owner instanceof LivingEntity thrower) {
                thrower.setLastHurtMob(target);
            }
            float damage = EnchantmentHelper.modifyDamage(level, ammo(), target, source, flatDamage());
            if (target.hurt(source, damage)) {
                if (target instanceof LivingEntity living) {
                    doKnockback(living, source);
                    EnchantmentHelper.doPostAttackEffectsWithItemSource(level, living, source, ammo());
                    doPostHurtEffects(living);
                }
            }
            playSound(SoundEvents.TRIDENT_HIT, 1.0F, 0.8F);
        }
        Vec3 motion = getDeltaMovement();
        setDeltaMovement(motion.x * -0.01, motion.y * -0.1, motion.z * -0.01);
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    @Override
    public void tickDespawn() {
        if (pickup != Pickup.ALLOWED || ++groundTicks % DESPAWN_SLOWDOWN == 0) {
            super.tickDespawn();
        }
    }

    @Override
    public void tick() {
        if (!inGround && !spent) {
            spinTicks++;
        }
        super.tick();
    }

    /** How far it has turned, edge first, in degrees. In the ground it stands on its edge. */
    public float spin(float partialTicks) {
        return inGround ? 0.0F : (spinTicks + (spent ? 0.0F : partialTicks)) * DEGREES_PER_TICK;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(SPENT, spent);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        spent = tag.getBoolean(SPENT);
    }
}
