package dev.gkissel.forgeweave.fabric.item;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * The questions vanilla asks an item without showing it the stack, or does not ask at all. Added to
 * {@code Item} by {@code ItemMixin}, which holds the answers a plain item gives. They are not default
 * methods here because two mods that both add a default method of one shape to the same class make the
 * game crash when it is called; a method in the class itself always wins.
 *
 * <p>The mixins only ask items that override something here, see {@link ItemHooks#answers}. Any other
 * item stays on vanilla's own path.
 */
public interface IItemExtension {

    /** How much of a durability loss of {@code amount} the stack takes. */
    default <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        throw added();
    }

    /** The modifiers of a stack that has none in its own component. */
    default ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        throw added();
    }

    default boolean canPerformAction(ItemInstance stack, ItemAbility ability) {
        throw added();
    }

    /** Where a sweep that hits {@code target} reaches. */
    default AABB getSweepHitBox(ItemStack stack, Player player, Entity target) {
        throw added();
    }

    /** The level that counts in play. What is stored on the stack can be less. */
    default int getEnchantmentLevel(ItemInstance stack, Holder<Enchantment> enchantment) {
        throw added();
    }

    /** Every enchantment that counts in play, for effects that run over all of them. */
    default ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        throw added();
    }

    /** Whether the table and the anvil may put {@code enchantment} on it. */
    default boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        throw added();
    }

    /** Whether two worn ones make a better one, in the crafting grid or the grindstone. */
    default boolean isCombineRepairable(ItemStack stack) {
        throw added();
    }

    /** Whether {@link #createEntity} replaces the plain item entity when it is dropped. */
    default boolean hasCustomEntity(ItemStack stack) {
        throw added();
    }

    @Nullable
    default Entity createEntity(Level level, Entity location, ItemStack stack) {
        throw added();
    }

    default boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        throw added();
    }

    /** A click on a block, before the block itself hears of it. Anything but PASS ends the click. */
    default InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        throw added();
    }

    /** A swing at {@code entity}. True means the item dealt with it and the swing ends here. */
    default boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        throw added();
    }

    /** The use ends, for whatever reason, with {@code count} ticks left. */
    default void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        throw added();
    }

    /** Whether the hand dips when the held stack turns from {@code oldStack} into {@code newStack}. */
    default boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        throw added();
    }

    /** Whether the same change starts the block being mined over. */
    default boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        throw added();
    }

    private static AssertionError added() {
        return new AssertionError("ItemMixin did not apply");
    }

    /** Whether an enderman may be looked at with this on the head. */
    default boolean isGazeDisguise(ItemStack stack, Player player, @Nullable LivingEntity entity) {
        throw new AssertionError("ItemMixin did not apply");
    }
}
