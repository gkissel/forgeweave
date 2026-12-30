package dev.gkissel.forgeweave.item;

import java.util.List;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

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
 * fraction because it <em>is</em> the ammo fraction, and the Broken state is "Empty". A tool
 * that cannot pay a full shot any more is Broken, upstream's own {@code useAmmo} endgame, but keeps the
 * points it has left ({@link #payForShot}).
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
     * The durability shots are paid from. A Broken tool has what it could not pay another shot with. Only the
     * one point {@link ToolItem#damageItem} never takes does not count.
     */
    public static int points(ItemStack stack) {
        int left = stack.getMaxDamage() - stack.getDamageValue();
        return isBroken(stack) && left <= 1 ? 0 : left;
    }

    /**
     * {@code ProjectileCore#useAmmo}: one shot costs {@link #ammoCost} durability, and a
     * tool that cannot pay another full shot is Broken. It keeps the points it has left for when it is
     * repaired or gets a shot back. Creative mode never pays ({@code ItemStack#hurtAndBreak} skips players
     * with infinite materials), the reinforced roll can negate the cost and a trait can change it ({@link
     * ToolItem#damageItem}).
     *
     * @return the points the shot has cost, which is what its projectile carries ({@link #carry})
     */
    public static int payForShot(ItemStack stack, Player player, InteractionHand hand) {
        int before = points(stack);
        EquipmentSlot slot = hand == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        stack.hurtAndBreak(cost(stack), player, slot);
        int paid = before - points(stack);
        if (stack.getMaxDamage() - stack.getDamageValue() >= DURABILITY_PER_AMMO) {
            stack.remove(ForgeweaveDataComponents.BROKEN.get()); // an enchantment lowered the cost after the tool had given out
        } else if (!isBroken(stack)) {
            breakTool(stack, player);
        }
        return paid;
    }

    /**
     * {@code ProjectileCore#getProjectileStack}: the entity carries a copy holding exactly one ammo
     * and never Broken. {@link #carry} sets what the shot really cost.
     */
    public static ItemStack projectileStack(ItemStack stack) {
        ItemStack projectile = stack.copy();
        projectile.remove(ForgeweaveDataComponents.BROKEN.get());
        projectile.setDamageValue(Math.max(0, projectile.getMaxDamage() - cost(projectile)));
        return projectile;
    }

    /**
     * The other half of {@code ProjectileCore#getProjectileStack}: a shot carries the points it cost, and one
     * that cost nothing carries none. Only the stack to pick up changes, not the weapon the hit is worked out
     * from.
     */
    public static void carry(ItemStack carried, int points) {
        carried.setDamageValue(Math.max(0, carried.getMaxDamage() - points));
    }

    /**
     * Upstream {@code TinkerProjectileHandler#pickup} via {@code AmmoHelper}: a picked-up projectile tops up
     * the matching tools in the inventory -- same item, same materials -- with the points it carries. Healing
     * across the Broken line is upstream's own {@code ToolHelper#healTool}, which un-breaks a tool the moment it
     * has durability again; {@code ToolAssemblyRecipes} clears the flag the same way on repair.
     *
     * <p>Each tool takes what it has room for, in the inventory's order, and {@code projectile} keeps the rest.
     * One with no ammo of its own ({@link #carry}) finds a tool with room the same way and adds nothing to it.
     *
     * @return whether nothing is left of the projectile. Otherwise it stays where it is
     */
    public static boolean restoreAmmo(Player player, ItemStack projectile) {
        if (!(projectile.getItem() instanceof AmmoToolItem)) {
            return false;
        }
        int left = points(projectile);
        boolean spent = false;
        for (int i = 0; i < player.getInventory().getContainerSize() && !spent; i++) {
            ItemStack candidate = player.getInventory().getItem(i);
            if (candidate.getItem() != projectile.getItem()
                    || !Objects.equals(candidate.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()),
                            projectile.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()))) {
                continue;
            }
            int room = candidate.getMaxDamage() - points(candidate);
            if (room <= 0) {
                continue;
            }
            int given = Math.min(room, left);
            if (given > 0) {
                candidate.setDamageValue(room - given);
                candidate.remove(ForgeweaveDataComponents.BROKEN.get());
            }
            left -= given;
            spent = left <= 0;
        }
        carry(projectile, left);
        return spent;
    }

    /** Nothing to aim without a full shot left. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return currentAmmo(stack) > 0 ? super.use(level, player, hand) : InteractionResultHolder.pass(stack);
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
