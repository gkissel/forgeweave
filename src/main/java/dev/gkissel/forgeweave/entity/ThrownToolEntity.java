package dev.gkissel.forgeweave.entity;

import java.util.Map;
import java.util.UUID;

import com.google.common.collect.MapMaker;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.combat.ProjectileReflect;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ThrownWeapon;
import dev.gkissel.forgeweave.tool.DamageXpLedger;

/**
 * A thrown tool (issue #1326): the entity holds the very stack that left the hand, so its traits,
 * modifiers and XP are the tool's own and nothing has to be copied back when it returns. A new thrown
 * weapon needs an {@link EntityType}, a {@code ToolItem} that is a {@link ThrownWeapon} and
 * {@code combat.HeldThrow} as its right click, which calls {@link #launch}.
 *
 * <p>A {@link ThrownTrident} because everything that knows vanilla's trident then knows this: Loyalty's
 * flight home, the battlesign's reflect ({@link ProjectileReflect}) and other mods.
 *
 * <h2>The tool is never lost and never there twice</h2>
 *
 * <ul>
 *   <li>{@link #launch} takes the stack out of the hand before the entity joins the level, and puts it
 *       back if something refuses the entity.
 *   <li>One that a player can pick up never despawns, however long it lies there. Unloaded chunks and
 *       other dimensions just keep it, and only its thrower takes it while they are on the server.
 *   <li>Below the world, Loyalty turns it around. Without Loyalty it drops where it was thrown from.
 *   <li>If the thrower died or became a spectator, one that is on its way home drops as an item, which
 *       does not despawn either ({@link IndestructibleItemEntity}).
 *   <li>A full inventory leaves it in the world.
 * </ul>
 */
public class ThrownToolEntity extends ThrownTrident {

    /** The tool, for the client to draw. The server's own copy of the truth is the pickup stack. */
    private static final EntityDataAccessor<ItemStack> TOOL =
            SynchedEntityData.defineId(ThrownToolEntity.class, EntityDataSerializers.ITEM_STACK);

    private static final String ORIGIN = "forgeweave:origin";
    private static final String WORN = "forgeweave:worn";
    private static final String DROP_TRIED = "forgeweave:drop_tried";
    /** Durability one throw costs, whatever it hits. */
    private static final int WEAR = 1;
    private static final double HIDDEN_WITHIN_SQR = 12.25;

    /** Every loaded thrown tool on the server by its {@code tool_id}, for {@link #find}. */
    private static final Map<UUID, ThrownToolEntity> LOADED = new MapMaker().weakValues().makeMap();

    /** Where the thrower stood, or where it came out of the last portal. */
    private Vec3 origin = Vec3.ZERO;
    /** Whether it has just been through a portal, and {@link #origin} is from the other side. */
    private boolean arrived;
    /** Whether it has tried to become an item. A level or a mod that refused it once is not asked again. */
    private boolean dropTried;
    /** Whether this throw has cost its durability yet. */
    private boolean worn;

    public ThrownToolEntity(EntityType<? extends ThrownToolEntity> type, Level level) {
        super(type, level);
    }

    /**
     * Throws what {@code player} has in {@code hand}, straight where they look.
     *
     * @return the thrown tool, or {@code null} if the level refused it, and then it is still in the hand
     */
    @Nullable
    public static ThrownToolEntity launch(EntityType<? extends ThrownToolEntity> type, ServerLevel level,
            Player player, InteractionHand hand, float speed) {
        ThrownToolEntity thrown = type.create(level);
        ItemStack held = player.getItemInHand(hand);
        if (thrown == null || held.isEmpty()) {
            return null;
        }
        DamageXpLedger.toolId(held); // What find knows it by.
        boolean infinite = player.hasInfiniteMaterials();
        thrown.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        thrown.setOwner(player);
        thrown.pickup = infinite ? Pickup.CREATIVE_ONLY : Pickup.ALLOWED;
        thrown.origin = player.position();
        thrown.setPickupItemStack(held.copy());
        thrown.setCustomName(held.get(DataComponents.CUSTOM_NAME));
        thrown.entityData.set(ID_LOYALTY, (byte) Mth.clamp(
                EnchantmentHelper.getTridentReturnToOwnerAcceleration(level, held, thrown), 0, Byte.MAX_VALUE));
        thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, speed, 0.0F);
        if (!infinite) {
            player.setItemInHand(hand, ItemStack.EMPTY);
        }
        if (level.addFreshEntity(thrown)) {
            return thrown;
        }
        if (!infinite) {
            player.setItemInHand(hand, held);
        }
        return null;
    }

    /** The loaded thrown tool with this {@code tool_id}, wherever it is, for XP it earned while out of the hand. */
    @Nullable
    public static ThrownToolEntity find(MinecraftServer server, UUID toolId) {
        ThrownToolEntity thrown = LOADED.get(toolId);
        return thrown != null && !thrown.isRemoved() && thrown.level().getServer() == server ? thrown : null;
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        UUID id = tool().get(ForgeweaveDataComponents.TOOL_ID.get());
        if (!level().isClientSide && id != null) {
            LOADED.put(id, this);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        UUID id = tool().get(ForgeweaveDataComponents.TOOL_ID.get());
        if (!level().isClientSide && id != null) {
            LOADED.remove(id, this);
        }
    }

    /** The tool itself. On the server a write to it stays with the tool. */
    public ItemStack tool() {
        return level().isClientSide ? entityData.get(TOOL) : getPickupItemStackOrigin();
    }

    /** Where it was thrown from, or where it came out if it has been through a portal since. */
    public Vec3 origin() {
        if (arrived) {
            arrived = false;
            origin = position();
        }
        return origin;
    }

    /** Coordinates mean nothing on the other side of a portal, so its flight starts again where it comes out. */
    @Nullable
    @Override
    public Entity changeDimension(DimensionTransition transition) {
        Entity there = super.changeDimension(transition);
        if (there instanceof ThrownToolEntity thrown) {
            thrown.arrived = true;
        }
        return there;
    }

    /** What every way into another dimension copies an entity with. It is placed there afterwards. */
    @Override
    public void restoreFrom(Entity other) {
        super.restoreFrom(other);
        arrived = true;
    }

    /** Whether it has hit something, or is on its way home, and hurts nobody any more. */
    public boolean isSpent() {
        return dealtDamage || isNoPhysics();
    }

    private int loyalty() {
        return entityData.get(ID_LOYALTY);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TOOL, ItemStack.EMPTY);
    }

    @Override
    protected void setPickupItemStack(ItemStack stack) {
        super.setPickupItemStack(stack);
        syncTool();
    }

    private void syncTool() {
        entityData.set(TOOL, getPickupItemStackOrigin().copy());
    }

    /** Only for one that came from a command with no item in its data. */
    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(ForgeweaveItems.TOOL_TRIDENT.get());
    }

    // ------------------------------------------------------------------ the hit

    /** What this throw deals to {@code target}, before seams and armor. */
    public float damageAgainst(ServerLevel level, Entity target, DamageSource source) {
        ItemStack tool = tool();
        float damage = tool.getItem() instanceof ThrownWeapon weapon ? weapon.throwDamage(tool) : 0.0F;
        return EnchantmentHelper.modifyDamage(level, tool, target, source, damage);
    }

    /** Public so that a test can have it hit something. */
    @Override
    public void onHitEntity(EntityHitResult result) {
        dealtDamage = true;
        if (level() instanceof ServerLevel level) {
            Entity target = result.getEntity();
            Entity owner = getOwner();
            DamageSource source = damageSources().trident(this, owner);
            if (owner instanceof LivingEntity thrower) {
                thrower.setLastHurtMob(target);
            }
            if (target.hurt(source, damageAgainst(level, target, source))) {
                EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, source, tool());
                if (target instanceof LivingEntity living) {
                    doPostHurtEffects(living);
                }
            }
            wear();
            playSound(SoundEvents.TRIDENT_HIT, 1.0F, 1.0F);
        }
        // Stops where it hit and falls, or turns for home.
        Vec3 motion = getDeltaMovement();
        setDeltaMovement(motion.x * -0.01, motion.y * -0.1, motion.z * -0.01);
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        wear();
    }

    /** Once per throw, and after the blow, so the throw that wears a tool out still counts. */
    private void wear() {
        if (worn || !(level() instanceof ServerLevel level)) {
            return;
        }
        worn = true;
        if (pickup == Pickup.ALLOWED) {
            tool().hurtAndBreak(WEAR, level, getOwner() instanceof LivingEntity thrower ? thrower : null, item -> {});
        }
        syncTool(); // the client may have to draw it Broken now
    }

    // ------------------------------------------------------------------ the way back

    /**
     * The thrower, if they are in this dimension. Vanilla goes on answering with a player who left it, and
     * a trident on its way home would fly to where they stand in the other one.
     */
    @Nullable
    @Override
    public Entity getOwner() {
        Entity owner = super.getOwner();
        return owner == null || owner.level() != level() ? null : owner;
    }

    @Override
    public void tick() {
        origin();
        if (!level().isClientSide && loyalty() > 0 && isSpent() && pickup == Pickup.ALLOWED) {
            Entity owner = getOwner();
            if (owner != null && (!owner.isAlive() || owner.isSpectator())) {
                dropAsItem();
                return; // Vanilla's own tick would drop a second one.
            }
        }
        if (isNoPhysics() && getOwner() == null) {
            setDeltaMovement(Vec3.ZERO); // On its way to somebody who left: waits where it is.
        }
        super.tick();
    }

    @Override
    protected void onBelowWorld() {
        if (level().isClientSide) {
            return; // The server decides.
        }
        ProjectileReflect.returnToThrower(this); // One that was sent back and hit nothing is still its thrower's.
        if (loyalty() > 0) {
            wear();
            dealtDamage = true;
            setNoPhysics(true);
        } else if (pickup == Pickup.ALLOWED) {
            wear();
            dropAsItem();
        } else {
            super.onBelowWorld();
        }
    }

    /**
     * Turns into an item where it is, or where it was thrown from if there is nothing under it to land on.
     * With no ground there either, thrown in mid-air above the void, the item stays up.
     *
     * <p>It tries once. If a mod turns the item away, the thrown tool goes to that place itself and waits to
     * be picked up. A mod that took the item for itself has removed or emptied it, and then the thrown tool is
     * done.
     */
    private void dropAsItem() {
        if (isRemoved()) {
            return;
        }
        Vec3 place = hasGround(position()) ? position() : origin();
        boolean floats = !hasGround(place);
        if (dropTried) {
            waitAt(place);
            return;
        }
        dropTried = true;
        IndestructibleItemEntity item =
                new IndestructibleItemEntity(ForgeweaveEntities.INDESTRUCTIBLE_ITEM.get(), level());
        item.setPos(place);
        item.setItem(getPickupItem());
        item.setNoGravity(floats);
        item.setDefaultPickUpDelay();
        level().getChunkAt(item.blockPosition());
        if (level().addFreshEntity(item) || item.isRemoved() || item.getItem().isEmpty()) {
            discard();
        } else {
            waitAt(place);
        }
    }

    private void waitAt(Vec3 place) {
        dealtDamage = true;
        setNoPhysics(true); // Anyone who may have it can pick it up out of the air.
        setDeltaMovement(Vec3.ZERO);
        setPos(place);
    }

    private boolean hasGround(Vec3 place) {
        int bottom = level().getMinBuildHeight();
        return place.y >= bottom && level().clip(new ClipContext(place, new Vec3(place.x, bottom - 1.0, place.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS;
    }

    /** As with vanilla's trident the thrower's alone, but also while they are in another dimension. */
    @Override
    public void playerTouch(Player player) {
        if (level().isClientSide || isRemoved() || !(inGround || isNoPhysics()) || shakeTime > 0 || !mayTake(player)) {
            return;
        }
        if (tryPickup(player)) {
            player.take(this, 1);
            discard();
        }
    }

    private boolean mayTake(Player player) {
        MinecraftServer server = level().getServer();
        return ownerUUID == null || ownerUUID.equals(player.getUUID())
                || server != null && server.getPlayerList().getPlayer(ownerUUID) == null;
    }

    /**
     * Checks for room first, because {@code Inventory#add} takes an item from a creative player with none.
     * One thrown in creative was never out of the inventory, so it only ever vanishes.
     */
    @Override
    protected boolean tryPickup(Player player) {
        return switch (pickup) {
            case ALLOWED -> player.getInventory().getFreeSlot() >= 0 && player.getInventory().add(getPickupItem());
            case CREATIVE_ONLY -> player.hasInfiniteMaterials() || isNoPhysics();
            case DISALLOWED -> false;
        };
    }

    @Override
    public void tickDespawn() {
        if (pickup != Pickup.ALLOWED) {
            super.tickDespawn();
        }
    }

    // ------------------------------------------------------------------ the client

    /**
     * Not in its thrower's face: it starts at their eyes, and its first two ticks would fill the view. The
     * same distance vanilla hides a snowball within.
     */
    @Override
    public boolean shouldRender(double cameraX, double cameraY, double cameraZ) {
        return (tickCount >= 2 || distanceToSqr(cameraX, cameraY, cameraZ) >= HIDDEN_WITHIN_SQR)
                && super.shouldRender(cameraX, cameraY, cameraZ);
    }

    /** It appears pointing where it flies, and does not turn there from north over its first tick. */
    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        yRotO = getYRot();
        xRotO = getXRot();
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ListTag place = new ListTag();
        Vec3 from = origin();
        place.add(DoubleTag.valueOf(from.x));
        place.add(DoubleTag.valueOf(from.y));
        place.add(DoubleTag.valueOf(from.z));
        tag.put(ORIGIN, place);
        tag.putBoolean(WORN, worn);
        tag.putBoolean(DROP_TRIED, dropTried);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ListTag place = tag.getList(ORIGIN, Tag.TAG_DOUBLE);
        origin = place.size() == 3 ? new Vec3(place.getDouble(0), place.getDouble(1), place.getDouble(2)) : position();
        worn = tag.getBoolean(WORN);
        dropTried = tag.getBoolean(DROP_TRIED);
    }
}
