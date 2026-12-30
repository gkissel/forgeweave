package dev.gkissel.forgeweave.entity;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.DamageXpLedger;

/**
 * One throw of an {@link AmmoToolItem} that is thrown by hand: the shuriken, and the kunai and the francisca (issue #1499). The
 * tool stays with its thrower and what flies is a copy of it that holds one throw, for its damage, traits,
 * modifiers and looks. A weapon that leaves the hand whole is a {@link ThrownToolEntity} instead.
 *
 * <p>That copy is never an item in anybody's hands. Picking the projectile up adds its throw to a matching tool
 * ({@link AmmoToolItem#restoreAmmo}), and {@link #getPickupItem} and {@link #getPickupItemStackOrigin}, which
 * vanilla and other mods read, answer with nothing. Our own code asks for {@link #ammo}.
 */
public abstract class ThrownAmmoEntity extends AbstractArrow implements IEntityWithComplexSpawn {

    /** Taken off the damage before vanilla rounds it up, so float noise cannot turn 6 into 7. */
    private static final double ROUNDING = 1.0E-3;
    private static final int HIDDEN_TICKS = 2;

    protected ThrownAmmoEntity(EntityType<? extends ThrownAmmoEntity> type, Level level) {
        super(type, level);
    }

    /** @param stack one throw's worth of the tool, which is also the weapon whose traits and modifiers ride the hit */
    protected ThrownAmmoEntity(EntityType<? extends ThrownAmmoEntity> type, Level level, LivingEntity owner,
            ItemStack stack) {
        super(type, owner, level, stack, stack);
    }

    /** Makes the projectile of one kind of tool. */
    @FunctionalInterface
    public interface Factory {
        ThrownAmmoEntity create(Level level, LivingEntity owner, ItemStack stack);
    }

    /**
     * Throws one of what {@code player} has in {@code hand}, straight where they look. The throw is paid for
     * once the level has taken the projectile, so one that is refused costs nothing.
     *
     * <p>Pickup follows the bows: a creative throw is for creative players only, and one that cost nothing
     * gives nothing back.
     *
     * @return the projectile, or {@code null} if the level refused it
     */
    @Nullable
    public static ThrownAmmoEntity launch(Factory factory, ServerLevel level, Player player, InteractionHand hand,
            float speed) {
        ItemStack held = player.getItemInHand(hand);
        DamageXpLedger.toolId(held); // before the copy is made, so the copy can be matched to the tool
        ThrownAmmoEntity thrown = factory.create(level, player, AmmoToolItem.projectileStack(held));
        Vec3 view = player.getViewVector(1.0F);
        thrown.shoot(view.x, view.y, view.z, speed, 0.0F);
        thrown.pickup = Pickup.DISALLOWED;
        if (!level.addFreshEntity(thrown)) {
            return null;
        }
        int had = held.getMaxDamage() - held.getDamageValue();
        boolean paid = AmmoToolItem.useAmmo(held, player, hand);
        if (!paid) {
            AmmoToolItem.carryNoAmmo(thrown.ammo());
        } else if (!ToolItem.isBroken(held)) { // A trait can make a throw cheaper. It gives back what it cost.
            int cost = had - (held.getMaxDamage() - held.getDamageValue());
            thrown.ammo().setDamageValue(Math.max(thrown.ammo().getDamageValue(), held.getMaxDamage() - cost));
        }
        thrown.pickup = player.hasInfiniteMaterials() ? Pickup.CREATIVE_ONLY
                : paid ? Pickup.ALLOWED : Pickup.DISALLOWED;
        return thrown;
    }

    /** The copy of the tool that this throw carries, with one throw's durability left or none. */
    public ItemStack ammo() {
        return super.getPickupItemStackOrigin();
    }

    @Override
    protected ItemStack getPickupItem() {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getPickupItemStackOrigin() {
        return ItemStack.EMPTY;
    }

    /** Never reached with a real tool aboard; vanilla requires a non-null default. */
    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Items.AIR);
    }

    /** One that was picked up is gone for whoever touches it next. */
    @Override
    public void playerTouch(Player player) {
        if (!isRemoved()) {
            super.playerTouch(player);
        }
    }

    /**
     * Upstream {@code EntityProjectileBase#onCollideWithPlayer}: a matching tool in the inventory that has
     * room, or is Empty, takes the throw back. Without one the projectile stays where it is.
     */
    @Override
    protected boolean tryPickup(Player player) {
        return switch (pickup) {
            case ALLOWED -> AmmoToolItem.restoreAmmo(player, ammo());
            case CREATIVE_ONLY -> player.hasInfiniteMaterials();
            case DISALLOWED -> false;
        };
    }

    /** Vanilla's: gone after a minute on the ground. Public so that a test can wait it out. */
    @Override
    public void tickDespawn() {
        super.tickDespawn();
    }

    /** Fins, as on a Tool Station arrow. */
    @Override
    protected float getWaterInertia() {
        return ForgeweaveModifiers.hasFins(ammo()) ? ArrowEntity.FINS_WATER_INERTIA : super.getWaterInertia();
    }

    /** Flat tool damage through vanilla's formula, which multiplies by the speed. Public so that a test can have it hit something. */
    @Override
    public void onHitEntity(EntityHitResult result) {
        ArrowEntity.keepMoving(this);
        settleBaseDamage();
        super.onHitEntity(result);
    }

    /** Vanilla calls this once a hit has done damage, while the projectile is still there and still has its speed. */
    @Override
    protected void doPostHurtEffects(LivingEntity target) {
        super.doPostHurtEffects(target);
        if (level() instanceof ServerLevel level) {
            stickIn(level, target);
        }
    }

    /**
     * Leaves the weapon in the body of {@code target}. This one is used up, so it is only drawn there
     * ({@link StuckWeapons}), instead of the arrow that vanilla has just stuck in a player.
     */
    protected void stickIn(ServerLevel level, LivingEntity target) {
        target.setArrowCount(Math.max(0, target.getArrowCount() - 1));
        if (target.isAlive()) {
            StuckWeaponPayload.send(level, this, target, HitPlace.of(this, target));
        }
    }

    /** What a hit deals before seams and armor: the tool's attack, rounded up as vanilla does with every arrow's. */
    protected final int flatDamage() {
        return ammo().getItem() instanceof AmmoToolItem tool
                ? Mth.ceil(Math.max(0.0, tool.attackDamage(ammo()) - ROUNDING)) : 0;
    }

    /** Sets the base damage that lands the tool's flat attack at the current speed. */
    public void settleBaseDamage() {
        double speed = (float) getDeltaMovement().length();
        ItemStack stack = ammo();
        if (speed > 1.0E-5 && stack.getItem() instanceof AmmoToolItem tool) {
            setBaseDamage(Math.max(0.0, tool.attackDamage(stack) - ROUNDING) / speed);
        }
    }

    /**
     * Issue #697: vanilla never syncs {@code AbstractArrow#pickupItemStack}, and the renderers draw that
     * stack's item model. Upstream 1.12's {@code EntityProjectileBase} ships it in its spawn data too.
     */
    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, ammo());
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        setPickupItemStack(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
        // The spawn packet leaves the last tick's rotation at 0, and it would be seen turning into its flight from there.
        yRotO = getYRot();
        xRotO = getXRot();
    }

    /** Not for its first two ticks, which it spends coming out of its thrower's head, as vanilla does with a snowball. */
    @Override
    public boolean shouldRender(double x, double y, double z) {
        return tickCount >= HIDDEN_TICKS && super.shouldRender(x, y, z);
    }
}
