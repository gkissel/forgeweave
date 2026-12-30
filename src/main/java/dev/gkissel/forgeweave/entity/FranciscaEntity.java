package dev.gkissel.forgeweave.entity;

import java.util.Objects;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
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
    private static final String THROWER = "forgeweave:thrower";
    private static final String SAFE_PLACE = "forgeweave:safe_place";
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
    /** Who threw it first. No initial value: the constructor above this one sets it already. */
    @Nullable
    private UUID thrower;
    /** The last place it could lie: where its thrower stood, then where its target stood on the ground. */
    @Nullable
    private Vec3 safePlace;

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

    /** The first one is its thrower. A battlesign makes it somebody else's after that. */
    @Override
    public void setOwner(@Nullable Entity owner) {
        super.setOwner(owner);
        if (thrower == null && owner != null) {
            thrower = owner.getUUID();
        }
    }

    /**
     * One that took part in a fight does not end below the world, wherever its target or a battlesign sent it.
     * It goes back into its thrower's tool, and what has no room there, or all of it while they are away, lies
     * at the last safe place. A miss is gone, as every arrow is.
     */
    @Override
    protected void onBelowWorld() {
        if (level().isClientSide) {
            return; // the server decides, and may put it somewhere else
        }
        if (!(level() instanceof ServerLevel level) || pickup != Pickup.ALLOWED
                || !spent && Objects.equals(ownerUUID, thrower)) {
            super.onBelowWorld();
            return;
        }
        Player player = thrower == null ? null : level.getServer().getPlayerList().getPlayer(thrower);
        if (player != null && player.isAlive() && AmmoToolItem.restoreAmmo(player, ammo())) {
            discard();
            return;
        }
        spent = true;
        letGo();
        Vec3 place = safePlace == null ? position() : safePlace;
        level.getChunkAt(BlockPos.containing(place));
        setPos(place);
        hasImpulse = true; // for clients to hear of the new place at once
        setNoPhysics(!hasGround(place)); // with nothing to lie on it stays in the air, where it can be picked up
    }

    /** What every way into another dimension copies an entity with. The old place means nothing there. */
    @Override
    public void restoreFrom(Entity other) {
        super.restoreFrom(other);
        safePlace = null;
    }

    private boolean hasGround(Vec3 place) {
        int bottom = level().getMinBuildHeight();
        return place.y >= bottom && level().clip(new ClipContext(place, new Vec3(place.x, bottom - 1.0, place.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS;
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
        if (!level().isClientSide && safePlace == null) {
            Entity owner = getOwner();
            safePlace = owner == null || owner.level() != level() ? position() : owner.position();
        }
        if (!level().isClientSide && isStuck() && (bodyIsGone() || ++stuckTicks > STUCK_TICKS)) {
            letGo();
        }
        if (isStuck()) {
            LivingEntity host = stuckIn();
            if (host != null) {
                follow(host);
                if (host.onGround()) {
                    safePlace = host.position();
                }
            }
            baseTick();
            return;
        }
        if (!inGround && !spent) {
            spinTicks++;
        }
        super.tick();
        if (!level().isClientSide && isNoPhysics() && !isRemoved()) {
            tickDespawn(); // vanilla only counts for one that is in a block
        }
    }

    /** How far it has turned, edge first, in degrees. In the ground it stands on its edge. */
    public float spin(float partialTicks) {
        return inGround || isStuck() ? 0.0F : (spinTicks + (spent ? 0.0F : partialTicks)) * DEGREES_PER_TICK;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(SPENT, spent);
        if (thrower != null) {
            tag.putUUID(THROWER, thrower);
        }
        if (safePlace != null) {
            tag.put(SAFE_PLACE, newDoubleList(safePlace.x, safePlace.y, safePlace.z));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        spent = tag.getBoolean(SPENT);
        thrower = tag.hasUUID(THROWER) ? tag.getUUID(THROWER) : ownerUUID;
        ListTag place = tag.getList(SAFE_PLACE, Tag.TAG_DOUBLE);
        safePlace = place.size() == 3 ? new Vec3(place.getDouble(0), place.getDouble(1), place.getDouble(2)) : null;
        if (isStuck()) {
            letGo();
        }
    }
}
