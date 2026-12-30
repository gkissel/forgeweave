package dev.gkissel.forgeweave.block;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.fluids.FluidType;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * What being inside a {@link SlimeChannelBlock} does besides the push: the entity moves as if it were
 * in water, and a dropped item does not despawn. Ported from upstream 1.12's
 * {@code BlockSlimeChannel#isEntityInsideMaterial} and its {@code EventHandler} (NOTICE.md).
 *
 * <p>1.12 Forge asks a block whether an entity in it is in water. NeoForge only knows fluids, and 26.x
 * keeps an entity's fluids in an {@link EntityFluidInteraction} it fills once a tick. Everything alive
 * gets one that also counts a channel as water, so swimming, jumping, floating mobs and the splash all
 * follow from the game's own code, on both sides. 1.21.1 does this in {@code LivingBreatheEvent}, which
 * no longer runs on the client.
 */
@EventBusSubscriber(modid = Forgeweave.MODID)
public final class SlimeChannelMovement {

    /** How far 1.12 shrinks an entity's box, top and bottom, before looking for water around it. */
    private static final double WATER_MARGIN = 0.4D;
    /** The share of an entity's gravity that pulls it down in water each tick: 1.12's, then today's. */
    private static final double OLD_WATER_GRAVITY = 1.0D / 4.0D;
    private static final double WATER_GRAVITY = 1.0D / 16.0D;
    /** What water leaves of a swimmer's speed each tick. */
    private static final double WATER_DRAG = 0.8D;
    /** The game's upward speeds in water: the jump key's each tick, and the hop out against a wall. */
    private static final double SWIM_UP = 0.04D;
    private static final double HOP = 0.3F;
    /** An item's age counter is a short that starts over with {@code setExtendedLifetime}. */
    private static final int MAX_ITEM_AGE = 32_000;

    @SubscribeEvent
    static void onConstruct(EntityEvent.EntityConstructing event) {
        if (event.getEntity() instanceof LivingEntity entity) {
            entity.fluidInteraction = new ChannelFluids();
        }
    }

    /** The game's fluid check, with water added for an entity in a channel. */
    private static final class ChannelFluids extends EntityFluidInteraction {

        private int lastTick = -1;
        private double speedAtStart;
        private int lastPush = -1;
        private double hop;

        private ChannelFluids() {
            super(Set.of()); // the two fluids 26.x names here go unread: NeoForge tracks every fluid
        }

        @Override
        public boolean update(Entity entity, Predicate<FluidType> pushes) {
            boolean inFluid = super.update(entity, pushes);
            // Landing checks the fluids a second time in the same tick; the pull below is once a tick.
            boolean firstCheck = entity.tickCount != lastTick;
            lastTick = entity.tickCount;
            if (entity.getVehicle() instanceof AbstractBoat || !isInChannel(entity)) {
                return inFluid;
            }
            entity.resetFallDistance();
            entity.clearFire();
            if (!isInFluid(NeoForgeMod.WATER_TYPE.value())) {
                // Deep enough to swim in even on the ground: 1.12 swims whenever its water flag is set.
                getOrCreateTrackerFor(Fluids.WATER.builtInRegistryHolder()).height = entity.getFluidJumpThreshold() + 0.1D;
                if (firstCheck) {
                    pullDown((LivingEntity) entity);
                    speedAtStart = entity.getDeltaMovement().y;
                }
            }
            return true;
        }

        /**
         * Undoes the hop water gives a swimmer against a wall, when it is the flow that holds it there. On
         * 1.12 the push came first and the game saw the wall was in the way.
         */
        private void stayDown(LivingEntity entity, Vec3 push) {
            Vec3 speed = entity.getDeltaMovement();
            double swum = (speedAtStart + (entity.isJumping() ? SWIM_UP : 0)) * WATER_DRAG
                    - (entity.isSprinting() ? 0 : entity.getGravity() * WATER_GRAVITY);
            if (lastPush != entity.tickCount) {
                lastPush = entity.tickCount;
                hop = entity.horizontalCollision && speed.y == HOP ? HOP - swum : 0;
            }
            if (hop != 0 && !entity.level().noCollision(entity, entity.getBoundingBox()
                    .move(push.x, swum + 0.6D - entity.getY() + entity.yo, push.z))) {
                entity.setDeltaMovement(speed.subtract(0, hop, 0));
                hop = 0;
            }
        }
    }

    /**
     * Pushes something alive along the flow. The game slows a swimmer before a block can push it now, where
     * 1.12 did so after, so the push loses the same share here.
     */
    static void push(LivingEntity entity, Vec3 push) {
        Vec3 slowed = push.scale(WATER_DRAG);
        if (entity.fluidInteraction instanceof ChannelFluids fluids) {
            fluids.stayDown(entity, slowed);
        }
        entity.setDeltaMovement(entity.getDeltaMovement().add(slowed));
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
     * Water has pulled down four times weaker since 1.13, which would send things up a wall channel far
     * faster. This adds the rest of 1.12's pull. It goes by speed, so only the side that moves the entity
     * does it.
     */
    private static void pullDown(LivingEntity entity) {
        if (!SlimeChannelBlock.movesHere(entity) || entity instanceof Player player && player.getAbilities().flying) {
            return;
        }
        double gravity = entity.getGravity();
        if (entity.getDeltaMovement().y <= 0 && entity.hasEffect(MobEffects.SLOW_FALLING)) {
            gravity = Math.min(gravity, 0.01D);
        }
        double pull = gravity * (OLD_WATER_GRAVITY - (entity.isSprinting() ? 0 : WATER_GRAVITY));
        entity.setDeltaMovement(entity.getDeltaMovement().add(0, -pull, 0));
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

    /** Upstream's {@code tile.tconstruct.slime_channel.tooltip}, from the event as {@link PunjiBlock}'s is. */
    @SubscribeEvent
    static void onItemTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().getItem() instanceof BlockItem item && item.getBlock() instanceof SlimeChannelBlock) {
            List<Component> tooltip = event.getToolTip();
            tooltip.add(Math.min(1, tooltip.size()), Component.translatable("tooltip.forgeweave.slime_channel"));
        }
    }

    private SlimeChannelMovement() {}
}
