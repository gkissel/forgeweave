package dev.gkissel.forgeweave.entity;

import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The item entity every dropped Forgeweave tool spawns as (issue #447, parity audit T16): immune to
 * everything but the void, and it never despawns. Upstream 1.12 has exactly this
 * ({@code library/tinkering/IndestructibleEntityItem}, spawned from
 * {@code TinkersItem#hasCustomEntity}/{@code #createEntity}, which every {@code ToolCore} inherits),
 * and it is not optional there -- a tool represents hours of material and modifier investment, so
 * losing one to a stray creeper or a five-minute despawn timer is the failure mode the class exists
 * to prevent. {@link dev.gkissel.forgeweave.item.ToolItem} is the Forgeweave counterpart of
 * {@code TinkersItem} and hooks it the same way.
 *
 * <h2>What "indestructible" means</h2>
 *
 * <ul>
 *   <li>The vanilla invulnerable flag, set in the constructor, refuses every damage source that is not tagged
 *       {@code bypasses_invulnerability} -- fire, lava, explosions, cacti, a player's attack. 1.12
 *       spells the same rule out as "refuse everything except {@code OUT_OF_WORLD}"; the tag is the
 *       modern name for that one exception, and keeping it is what stops a tool that fell into the
 *       void from living forever underneath the world.
 *   <li>The entity type is built {@code fireImmune} on top of that ({@link ForgeweaveEntities}), so
 *       the entity does not visually burn while sitting in lava either -- vanilla's fire tick and the
 *       flame overlay read {@code Entity#fireImmune}, not the damage refusal.
 *   <li>{@code lifespan} is set past any reachable age, vanilla's expiry check being
 *       {@code age >= lifespan}. 1.12 gets the same result by cancelling {@code ItemExpireEvent}.
 * </ul>
 *
 * <p>Being a distinct registered entity type rather than a flag on a vanilla one is load-bearing:
 * the type id is what the region file stores, so a tool dropped before a restart is still
 * indestructible after it. Upstream 1.20 keeps the same shape for the same reason
 * ({@code library/tools/IndestructibleItemEntity}), which is where the modern-API details here come
 * from.
 */
@EventBusSubscriber(modid = Forgeweave.MODID)
public class IndestructibleItemEntity extends ItemEntity {

    /**
     * Past any age vanilla can reach: {@code ItemEntity#tick} expires the entity on
     * {@code age >= lifespan} and {@code age} is a tick counter that starts at zero.
     */
    private static final int NEVER = Integer.MAX_VALUE;
    /** The pickup delay {@code ItemEntity#setNeverPickUp} sets. */
    private static final int NEVER_PICKED_UP = Short.MAX_VALUE;
    /** The age {@code ItemEntity#setUnlimitedLifetime} sets, which never counts up. */
    private static final int UNLIMITED_AGE = Short.MIN_VALUE;
    /** How long a drop stays reserved for one player: vanilla's own lifetime of a dropped item. */
    private static final int RESERVED_TICKS = 6000;

    /** The vanilla entity this one stands in for, until it joins the level. */
    @Nullable
    private Entity replaced;

    /** The registry/deserialization constructor -- also the one the client builds the entity with. */
    public IndestructibleItemEntity(EntityType<? extends IndestructibleItemEntity> type, Level level) {
        super(type, level);
        this.lifespan = NEVER;
        // 26.1 made ItemEntity#hurtServer final; the vanilla invulnerable flag is the same refusal
        // (Entity#isInvulnerableToBase lets only bypasses_invulnerability through).
        this.setPermanentlyInvulnerable(true);
    }

    /** The drop constructor: {@code ToolItem#createEntity} replacing a vanilla item entity. */
    public IndestructibleItemEntity(Level level, Entity original, ItemStack stack) {
        this(ForgeweaveEntities.INDESTRUCTIBLE_ITEM.get(), level);
        this.setPos(original.getX(), original.getY(), original.getZ());
        this.setItem(stack);
        this.replaced = original;
    }

    /**
     * NeoForge builds the replacement while the original joins the level and adds it a task later. Code
     * that drops an item often finishes setting the original up in between, so it is read only now.
     * HIGHEST, for other listeners to see the finished entity. An original that was emptied in the
     * meantime gets no replacement.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onJoinLevel(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof IndestructibleItemEntity drop) || drop.replaced == null) {
            return;
        }
        drop.copyDropFrom(drop.replaced);
        drop.replaced = null;
        if (drop.getItem().isEmpty()) {
            event.setCanceled(true);
        }
    }

    /**
     * Carries over what the code that dropped the original decided: the stack, where it is, how it was
     * thrown and by whom, who may pick it up and how soon. {@code pickupDelay} has no accessor, so this
     * reads it back out of the entity's own saved tag -- upstream 1.12 does the same thing, and for the
     * same reason.
     *
     * <p>A drop nobody can ever pick up has nothing to protect, so it also keeps the time the original
     * had left.
     */
    private void copyDropFrom(Entity original) {
        this.setPos(original.position());
        this.setDeltaMovement(original.getDeltaMovement());
        if (!(original instanceof ItemEntity item)) {
            return;
        }
        this.setItem(item.getItem());
        TagValueOutput tag = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        item.saveWithoutId(tag);
        int pickupDelay = tag.buildResult().getShortOr("PickupDelay", (short) 0);
        this.setPickUpDelay(pickupDelay);
        this.setTarget(item.getTarget());
        if (item.getOwner() != null) {
            this.setThrower(item.getOwner());
        }
        if (pickupDelay == NEVER_PICKED_UP && item.getAge() != UNLIMITED_AGE) {
            this.lifespan = item.lifespan - item.getAge();
        }
    }

    /** Lifts the reservation once vanilla's drop would be gone, or nobody could take it if its player never returns. */
    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide() && this.getTarget() != null && this.getAge() >= RESERVED_TICKS) {
            this.setTarget(null);
        }
    }
}
