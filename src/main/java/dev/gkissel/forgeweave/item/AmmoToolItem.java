package dev.gkissel.forgeweave.item;

import java.util.List;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * A tool whose "durability" is an ammo counter -- upstream 1.12's {@code ProjectileCore} (issues
 * #448 and #653, parity audit T17), the shared layer under the shuriken, the kunai, the francisca and the material arrow.
 *
 * <p>Upstream abstracts ammo on top of durability: {@code durabilityPerAmmo = 10}
 * ({@link ToolConstants#DURABILITY_PER_AMMO}), ammo = durability / 10, spending one is
 * {@code ToolHelper#damageTool(stack, 10)} and reaching zero breaks the tool
 * ({@code ProjectileCore#useAmmo}). Everything Forgeweave already does to durability therefore
 * works on ammo unchanged: the reinforced negation roll and duritos/dense repricing ride
 * {@link ToolItem#damageItem}, station repair is the reload, the durability bar shows the ammo
 * fraction because it <em>is</em> the ammo fraction, and the Broken state is "Empty". A worn tool
 * that cannot pay a full shot any more (durability left but ammo 0 -- possible because
 * {@link ToolItem#damageItem} floors at {@code maxDamage - 1}) is broken outright, upstream's own
 * {@code useAmmo} endgame.
 *
 * <p>No melee: upstream adds {@code Category.NO_MELEE} and returns no melee attributes
 * ({@code ProjectileCore#getAttributeModifiers}); {@link #getDefaultAttributeModifiers} is
 * accordingly empty, so a swung projectile tool hits like a bare hand and {@code weapon = false}
 * keeps it out of every WEAPON-gated path.
 */
public abstract class AmmoToolItem extends ToolItem {

    /** {@code ProjectileCore}'s ratio; see {@link ToolConstants#DURABILITY_PER_AMMO}. */
    public static final int DURABILITY_PER_AMMO = ToolConstants.DURABILITY_PER_AMMO;

    protected AmmoToolItem(Properties properties, ToolConstants.Entry constants) {
        this(properties, constants, null);
    }

    /** @param innate what its hits and its right click do, or {@code null} as for every upstream projectile */
    protected AmmoToolItem(Properties properties, ToolConstants.Entry constants,
            @Nullable ForgeweaveInnates.Innate innate) {
        // Mines nothing, weapon = false: upstream never gives a projectile Category.WEAPON.
        super(properties, constants, List.of(), false, innate);
    }

    /** Durability one shot of {@code stack} costs: upstream's ratio, unless the tool counts its shots another way. */
    protected int ammoCost(ItemStack stack) {
        return DURABILITY_PER_AMMO;
    }

    private static int cost(ItemStack stack) {
        return stack.getItem() instanceof AmmoToolItem tool ? tool.ammoCost(stack) : DURABILITY_PER_AMMO;
    }

    /** Ammo left: {@code ProjectileCore#getCurrentAmmo} -- durability over the ratio, hard zero while Broken. */
    public static int currentAmmo(ItemStack stack) {
        if (isBroken(stack)) {
            return 0;
        }
        return (stack.getMaxDamage() - stack.getDamageValue()) / cost(stack);
    }

    /** {@code ProjectileCore#getMaxAmmo}. */
    public static int maxAmmo(ItemStack stack) {
        return stack.getMaxDamage() / cost(stack);
    }

    /**
     * {@code ProjectileCore#useAmmo}: one shot costs {@link #ammoCost} durability, and a
     * tool that cannot pay another full shot breaks outright. Returns whether ammo was actually
     * spent -- creative mode never pays ({@code ItemStack#hurtAndBreak} skips players with infinite
     * materials), and the reinforced roll can negate the cost ({@link ToolItem#damageItem}).
     */
    public static boolean useAmmo(ItemStack stack, Player player, InteractionHand hand) {
        int before = stack.getDamageValue();
        EquipmentSlot slot = hand == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        stack.hurtAndBreak(cost(stack), player, slot);
        boolean used = stack.getDamageValue() > before;
        if (used && currentAmmo(stack) <= 0 && !isBroken(stack)) {
            // Not enough durability left for another shot: upstream's useAmmo breakTool endgame.
            stack.hurtAndBreak(stack.getMaxDamage(), player, slot);
        }
        return used;
    }

    /**
     * {@code ProjectileCore#getProjectileStack}: the entity carries a copy holding exactly one ammo
     * and never Broken, so what sticks in the wall (and what a pickup hands back) is one shot's
     * worth of this tool.
     */
    public static ItemStack projectileStack(ItemStack stack) {
        ItemStack projectile = stack.copy();
        projectile.remove(ForgeweaveDataComponents.BROKEN.get());
        projectile.setDamageValue(Math.max(0, projectile.getMaxDamage() - cost(projectile)));
        return projectile;
    }

    /**
     * The other half of {@code ProjectileCore#getProjectileStack}: a shot that spent nothing carries no
     * ammo. Only the stack to pick up changes, not the weapon the hit is worked out from.
     */
    public static void carryNoAmmo(AbstractArrow projectile) {
        carryNoAmmo(projectile.getPickupItemStackOrigin());
    }

    /** As above, given the stack a projectile carries. */
    public static void carryNoAmmo(ItemStack carried) {
        carried.setDamageValue(carried.getMaxDamage());
    }

    /**
     * Upstream {@code TinkerProjectileHandler#pickup} via {@code AmmoHelper}: a picked-up projectile
     * first tops up a matching tool -- same item, same materials -- anywhere in the inventory by
     * the one ammo it carries. Healing across the Broken line is upstream's own {@code ToolHelper#healTool}, which
     * un-breaks a tool the moment it has durability again; {@code ToolAssemblyRecipes} clears the
     * flag the same way on repair.
     *
     * <p>A projectile with no ammo of its own ({@link #carryNoAmmo}) finds its stack the same way and adds
     * nothing to it.
     *
     * @return false when no matching stack has room. The projectile then stays where it is
     */
    public static boolean restoreAmmo(Player player, ItemStack projectile) {
        if (!(projectile.getItem() instanceof AmmoToolItem)) {
            return false;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack candidate = player.getInventory().getItem(i);
            if (candidate.getItem() != projectile.getItem()
                    || !Objects.equals(candidate.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()),
                            projectile.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()))) {
                continue;
            }
            if (!isBroken(candidate) && currentAmmo(candidate) >= maxAmmo(candidate)) {
                continue; // already full
            }
            int carried = projectile.getMaxDamage() - projectile.getDamageValue();
            if (carried <= 0) {
                return true;
            }
            // A Broken tool holds whatever ToolItem#damageItem's maxDamage - 1 floor left behind,
            // not a shot's worth (#697): un-breaking it is "exactly one ammo", upstream setAmmo(1).
            candidate.setDamageValue(isBroken(candidate)
                    ? Math.max(0, candidate.getMaxDamage() - carried)
                    : Math.max(0, candidate.getDamageValue() - carried));
            candidate.remove(ForgeweaveDataComponents.BROKEN.get());
            return true;
        }
        return false;
    }

    /**
     * No melee attributes at all -- upstream {@code ProjectileCore#getAttributeModifiers} returns
     * the empty per-slot map ("no special attributes for ranged weapons"); its stats reach the world
     * only through the launched entity.
     */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return ItemAttributeModifiers.EMPTY;
    }

    // The tooltip's "Ammo: x/y" line (upstream ProjectileCore#getInformation leads with it and
    // shows no durability line) is ToolTooltip#append's, via StationText#ammoStat (#697).
}
