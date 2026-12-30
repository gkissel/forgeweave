package dev.gkissel.forgeweave.fabric.event;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

/**
 * What the mixins call. Each method posts one event and hands back what the game should go on with, so
 * a mixin holds nothing but its place in vanilla's code. When nobody listens, most of them skip the event.
 */
public final class GameHooks {

    // ---------------------------------------------------------------- damage

    /** Damage is known to land. The caller checks {@link DamageContainer#getNewDamage} and the cancel. */
    public static LivingIncomingDamageEvent incoming(LivingEntity target, DamageSource source, float damage,
            @Nullable DamageContainer outer, int cooldownTicks) {
        return NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(target,
                new DamageContainer(source, damage, outer, cooldownTicks)));
    }

    @Nullable
    public static DamageContainer outer(DamageContainer blow) {
        return blow.outer;
    }

    public static int cooldownTicks(DamageContainer blow) {
        return blow.cooldownTicks;
    }

    /** The damage armor leaves, when vanilla's formula leaves {@code vanilla}. */
    public static float afterArmor(DamageContainer blow, float vanilla) {
        return blow.afterArmor(vanilla);
    }

    /**
     * All reductions are done: settles what the blow takes. A reduction can take more than there was. Listeners
     * see that, and the game gets nothing instead.
     *
     * @param armored what armor left
     * @param left    what effects and enchantments left of that, which vanilla never lets go below nothing
     */
    public static float settle(LivingEntity target, DamageContainer blow, float armored, float left) {
        blow.setNewDamage(armored < 0.0F ? armored : left);
        NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(target, blow));
        blow.settled = true;
        return Math.max(0.0F, blow.getNewDamage());
    }

    /** Health and absorption are paid. */
    public static void landed(LivingEntity target, @Nullable DamageContainer blow) {
        if (blow != null && blow.settled) {
            blow.settled = false;
            NeoForge.EVENT_BUS.post(new LivingDamageEvent.Post(target, blow));
        }
    }

    /** @return whether a shield is in the way, when vanilla says {@code covered} */
    public static boolean shieldBlock(LivingEntity defender, DamageContainer blow, boolean covered) {
        LivingShieldBlockEvent event = NeoForge.EVENT_BUS.post(new LivingShieldBlockEvent(defender, blow, covered));
        if (event.getBlocked()) {
            blow.setBlockedDamage(event.getBlockedDamage());
            blow.shieldDamage = event.shieldDamage();
        }
        return event.getBlocked();
    }

    public static float shieldDamage(DamageContainer blow) {
        return blow.shieldDamage;
    }

    /** @return whether the death is called off */
    public static boolean death(LivingEntity entity, DamageSource source) {
        return NeoForge.EVENT_BUS.post(new LivingDeathEvent(entity, source)).isCanceled();
    }

    public static int experience(LivingEntity dead, @Nullable Player attacker, int experience) {
        LivingExperienceDropEvent event = NeoForge.EVENT_BUS.post(new LivingExperienceDropEvent(dead, attacker, experience));
        return event.isCanceled() ? 0 : event.getDroppedExperience();
    }

    // ---------------------------------------------------------------- drops

    /**
     * Items and experience held back on their way into the world, until an event about all of them is over.
     * They are caught at the world's door and not where vanilla makes them, so what another mod drops in
     * vanilla's place is caught too.
     */
    private static final class Held {
        final List<ItemEntity> items = new ArrayList<>();
        /** Whether this is a block. An entity's experience has an event of its own. */
        final boolean block;
        /** Where the block is, or null for an entity. */
        @Nullable
        final BlockPos pos;
        int experience;
        /** Whether vanilla got as far as dropping something. */
        boolean dropped;

        Held(@Nullable BlockPos pos) {
            this.block = pos != null;
            this.pos = pos;
        }
    }

    /** The drops being gathered, innermost last. Only the server thread drops anything. */
    private static final Deque<Held> HELD = new ArrayDeque<>();

    /** @return whether {@code entity} was held back and must not enter the world now */
    public static boolean holdItem(Entity entity) {
        Held held = HELD.peekLast();
        if (held == null || !(entity instanceof ItemEntity item)) {
            return false;
        }
        held.items.add(item);
        return true;
    }

    /** @return whether the experience was held back */
    public static boolean holdExperience(int amount) {
        Held held = HELD.peekLast();
        if (held == null || !held.block) {
            return false;
        }
        held.experience += amount;
        return true;
    }

    /** Puts what is left of a block's experience into the world. */
    @FunctionalInterface
    public interface ExperienceDropper {
        void drop(int amount);
    }

    /**
     * Runs {@code vanilla} and then settles what it dropped. A player's break comes through here twice, from
     * {@code playerDestroy} and from {@code dropResources} inside it. The outer one posts the event, because
     * mods pay out more of what a block is worth after the inner one.
     */
    public static void blockDrops(ServerLevel level, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity,
            @Nullable Entity breaker, ItemStack tool, boolean drops, Runnable vanilla, ExperienceDropper experience) {
        Held outer = HELD.peekLast();
        if (drops && outer != null && pos.equals(outer.pos)) {
            outer.dropped = true;
            vanilla.run();
            return;
        }
        Held held = new Held(pos.immutable());
        held.dropped = drops;
        HELD.addLast(held);
        try {
            vanilla.run();
        } finally {
            HELD.removeLast();
        }
        if (!held.dropped && held.items.isEmpty() && held.experience == 0) {
            return; // a block that drops nothing this way, like ice that turns to water
        }
        BlockDropsEvent event = NeoForge.EVENT_BUS.post(new BlockDropsEvent(level, pos, state, blockEntity, held.items,
                breaker, tool, held.experience));
        if (event.isCanceled()) {
            return;
        }
        event.getDrops().forEach(level::addFreshEntity);
        if (event.getDroppedExperience() > 0) {
            experience.drop(event.getDroppedExperience());
        }
    }

    public static void entityDrops(ServerLevel level, LivingEntity dead, DamageSource source, boolean recentlyHit,
            Runnable vanilla) {
        Held held = new Held(null);
        HELD.addLast(held);
        try {
            vanilla.run();
        } finally {
            HELD.removeLast();
        }
        LivingDropsEvent event = NeoForge.EVENT_BUS.post(new LivingDropsEvent(dead, source, held.items, recentlyHit));
        if (!event.isCanceled()) {
            event.getDrops().forEach(level::addFreshEntity);
        }
    }

    // ---------------------------------------------------------------- movement

    /** @return whether {@code projectile} flies on as if it had hit nothing */
    public static boolean passesThrough(Projectile projectile, HitResult hit) {
        return hit.getType() != HitResult.Type.MISS
                && NeoForge.EVENT_BUS.post(new ProjectileImpactEvent(projectile, hit)).isCanceled();
    }

    // ---------------------------------------------------------------- items in use

    /** @return the ticks of use left, 0 or less to end it */
    public static int useTick(LivingEntity user, ItemStack item, int left) {
        if (!NeoForge.EVENT_BUS.hasListeners(LivingEntityUseItemEvent.Tick.class)) {
            return left;
        }
        LivingEntityUseItemEvent.Tick event = NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Tick(user, item, left));
        return event.isCanceled() ? 0 : event.getDuration();
    }

    public static PlayerInteractEvent.RightClickItem clickItem(Player player, InteractionHand hand) {
        return NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, hand));
    }

    public static InteractionResult clickEntityAt(Player player, Entity target, InteractionHand hand,
            java.util.function.Supplier<InteractionResult> vanilla) {
        PlayerInteractEvent.EntityInteractSpecific event =
                NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteractSpecific(player, hand, target));
        return event.isCanceled() ? event.getCancellationResult() : vanilla.get();
    }

    private GameHooks() {}
}
