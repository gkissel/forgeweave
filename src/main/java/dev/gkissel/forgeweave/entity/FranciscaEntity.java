package dev.gkissel.forgeweave.entity;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.item.AmmoToolItem;

/**
 * A thrown throwing axe (issue #1499). It is heavier than an arrow and turns end over end. A tool holds so few
 * of them that a hit does not use one up: it stays in what it struck for five seconds, drops there and lies on
 * the ground for five minutes.
 *
 * <p>While it is in a body it is still this entity, following that body around, and the only one that knows is
 * the server's. So whatever becomes of the body, dead, gone to another dimension, logged out or unloaded, the
 * axe is where it was last seen and drops. That it was stuck is not saved: one that is loaded again drops too.
 */
public class FranciscaEntity extends ThrownAmmoEntity {

    private static final String SPENT = "forgeweave:spent";
    private static final double GRAVITY = 0.08;
    /** Vanilla counts a minute on the ground, and this makes it count every fifth tick for one that can be picked up. */
    private static final int DESPAWN_SLOWDOWN = 5;
    /** A full turn in half a second. */
    private static final float DEGREES_PER_TICK = 36.0F;

    /** Ticks it stays in a body. */
    public static final int STUCK_TICKS = 100;

    /** The id of the body it is in, or -1. */
    private static final EntityDataAccessor<Integer> BODY =
            SynchedEntityData.defineId(FranciscaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> AT =
            SynchedEntityData.defineId(FranciscaEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> ALONG =
            SynchedEntityData.defineId(FranciscaEntity.class, EntityDataSerializers.VECTOR3);
    private static final int NO_BODY = -1;

    /** The body it is in, on the server, where an id could be somebody else's by now. */
    @Nullable
    private LivingEntity body;
    private int stuckTicks;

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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BODY, NO_BODY);
        builder.define(AT, new Vector3f());
        builder.define(ALONG, new Vector3f());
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

    // ------------------------------------------------------------------ in a body

    /** One it killed has nothing to hold it, and it drops at once. */
    @Override
    protected void stickIn(ServerLevel level, LivingEntity target) {
        if (!target.isAlive()) {
            return;
        }
        HitPlace place = HitPlace.of(this, target);
        entityData.set(AT, place.at());
        entityData.set(ALONG, place.along());
        entityData.set(BODY, target.getId());
        body = target;
        stuckTicks = 0;
    }

    /** Whether it is in a body, which a client may not know. */
    public boolean isStuck() {
        return entityData.get(BODY) != NO_BODY;
    }

    /** The body it is in, or {@code null}. */
    @Nullable
    public LivingEntity stuckIn() {
        if (!level().isClientSide) {
            return body;
        }
        return isStuck() && level().getEntity(entityData.get(BODY)) instanceof LivingEntity living ? living : null;
    }

    private void letGo() {
        entityData.set(BODY, NO_BODY);
        body = null;
        setDeltaMovement(Vec3.ZERO);
    }

    private boolean bodyIsGone() {
        return body == null || !body.isAlive() || body.isRemoved() || body.level() != level() || body.isSpectator();
    }

    /** Goes where its body goes. */
    private void follow(LivingEntity host) {
        HitPlace place = new HitPlace(entityData.get(AT), entityData.get(ALONG));
        Vec3 way = place.facing(host);
        setPos(place.on(host));
        setYRot((float) Mth.atan2(way.x, way.z) * Mth.RAD_TO_DEG);
        setXRot((float) Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG);
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            StuckWeapons.hold(host, this, place);
        }
    }

    /** A portal is the body's to go through. */
    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return !isStuck() && super.canUsePortal(allowPassengers);
    }

    /** One that a body took below the world goes back into its thrower's tool, if they are there to take it. */
    @Override
    protected void onBelowWorld() {
        if (!level().isClientSide && spent && pickup == Pickup.ALLOWED && getOwner() instanceof Player thrower) {
            AmmoToolItem.restoreAmmo(thrower, ammo());
        }
        super.onBelowWorld();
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
        if (!level().isClientSide && isStuck() && (bodyIsGone() || ++stuckTicks > STUCK_TICKS)) {
            letGo();
        }
        if (isStuck()) {
            LivingEntity host = stuckIn();
            if (host != null) {
                follow(host);
            }
            baseTick();
            return;
        }
        if (!inGround && !spent) {
            spinTicks++;
        }
        super.tick();
    }

    /** How far it has turned, edge first, in degrees. In the ground it stands on its edge. */
    public float spin(float partialTicks) {
        return inGround || isStuck() ? 0.0F : (spinTicks + (spent ? 0.0F : partialTicks)) * DEGREES_PER_TICK;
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
        if (isStuck()) {
            letGo();
        }
    }
}
