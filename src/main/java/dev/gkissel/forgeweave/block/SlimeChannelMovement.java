package dev.gkissel.forgeweave.block;

import java.util.Collections;
import java.util.Set;

import com.google.common.collect.MapMaker;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * What being inside a {@link SlimeChannelBlock} does besides the push: the entity moves as if it were
 * in water, and a dropped item does not despawn. Ported from upstream 1.12's
 * {@code BlockSlimeChannel#isEntityInsideMaterial} and its {@code EventHandler} (NOTICE.md).
 *
 * <p>1.12 Forge asks a block whether an entity in it is in water. NeoForge only knows fluids, so this
 * sets the flag itself in {@link LivingBreatheEvent}: that one runs on both sides, after the game has
 * worked the flag out for the tick and before anything moves.
 */
@EventBusSubscriber(modid = Forgeweave.MODID)
public final class SlimeChannelMovement {

    /** How far 1.12 shrinks an entity's box, top and bottom, before looking for water around it. */
    private static final double WATER_MARGIN = 0.4D;
    /** The share of an entity's gravity that pulls it down in water each tick: 1.12's, then today's. */
    private static final double OLD_WATER_GRAVITY = 1.0D / 4.0D;
    private static final double WATER_GRAVITY = 1.0D / 16.0D;
    /** 1.12's swimming goal jumps on four ticks out of five. */
    private static final float FLOAT_CHANCE = 0.8F;
    /** An item's age counter is a short that starts over with {@code setExtendedLifetime}. */
    private static final int MAX_ITEM_AGE = 32_000;

    /** Everything alive that was in a channel on its last tick, on either side of the game. */
    private static final Set<Entity> INSIDE = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onBreathe(LivingBreatheEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.getVehicle() instanceof Boat || !isInChannel(entity)) {
            if (!INSIDE.isEmpty()) {
                INSIDE.remove(entity);
            }
            return;
        }
        if (INSIDE.add(entity) && !entity.isInWater() && entity.tickCount > 1) {
            entity.doWaterSplashEffect();
        }
        if (!entity.isInWater()) {
            entity.wasTouchingWater = true;
            swim(entity);
        }
        entity.resetFallDistance();
        entity.clearFire();
    }

    /**
     * Whether {@code entity} is in the slime of any channel. The blocks come from a box shrunk the way
     * 1.12 looks for water, so feet that only dip into the top of one do not count.
     */
    public static boolean isInChannel(Entity entity) {
        AABB box = entity.getBoundingBox();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, Math.min(box.minY + WATER_MARGIN, box.maxY - WATER_MARGIN), box.minZ),
                BlockPos.containing(box.maxX, Math.max(box.minY + WATER_MARGIN, box.maxY - WATER_MARGIN), box.maxZ))) {
            BlockState state = entity.level().getBlockState(pos);
            if (state.getBlock() instanceof SlimeChannelBlock && SlimeChannelBlock.contains(state, pos, box)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Makes the coming tick of water movement act like 1.12's. Water has pulled down four times weaker
     * since 1.13, which would send things up a wall channel far faster, and the jump key only swims up
     * where there is fluid to measure; both go by speed, so only the side that moves the entity acts.
     */
    private static void swim(LivingEntity entity) {
        if (!SlimeChannelBlock.movesHere(entity) || entity instanceof Player player && player.getAbilities().flying) {
            return;
        }
        double gravity = entity.getGravity();
        if (entity.getDeltaMovement().y <= 0 && entity.hasEffect(MobEffects.SLOW_FALLING)) {
            gravity = Math.min(gravity, 0.01D);
        }
        double pull = gravity * (OLD_WATER_GRAVITY - (entity.isSprinting() ? 0 : WATER_GRAVITY));
        entity.setDeltaMovement(entity.getDeltaMovement().add(0, -pull, 0));

        if (entity.jumping) {
            entity.jumpInFluid(NeoForgeMod.WATER_TYPE.value());
        }
        // Longer than this tick lasts, so holding jump on the ground swims instead of leaping.
        entity.noJumpDelay = 2;
        if (entity instanceof Mob mob && mob.getNavigation().canFloat() && mob.getRandom().nextFloat() < FLOAT_CHANCE) {
            mob.getJumpControl().jump();
        }
    }

    /** Keeps a dropped item alive for as long as it is in a channel. */
    @SubscribeEvent
    static void onItemExpire(ItemExpireEvent event) {
        ItemEntity item = event.getEntity();
        if (!(item.level().getBlockState(item.blockPosition()).getBlock() instanceof SlimeChannelBlock)) {
            return;
        }
        if (item.hasPickUpDelay()) {
            return; // a drop nobody can pick up
        }
        if (item.getAge() > MAX_ITEM_AGE) {
            item.setExtendedLifetime();
        }
        event.addExtraLife(20);
    }

    private SlimeChannelMovement() {}
}
