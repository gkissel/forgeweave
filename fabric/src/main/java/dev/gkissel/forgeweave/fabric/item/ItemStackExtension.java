package dev.gkissel.forgeweave.fabric.item;

import java.util.function.Consumer;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;

import javax.annotation.Nullable;

/** Added to {@code ItemStack}, where {@code ItemStackMixin} answers. */
public interface ItemStackExtension {
    /** What the item offers, such as the fluid in it, or null. */
    @Nullable
    default <T> T getCapability(dev.gkissel.forgeweave.fabric.transfer.ItemCapability<T> capability) {
        return capability.find((ItemStack) (Object) this);
    }

    /** What is left in the grid when it is crafted with, or nothing. */
    default ItemStack getCraftingRemainingItem() {
        return ((ItemStack) (Object) this).getRecipeRemainder();
    }

    /** The modifiers that count: the stack's own component, or what its item gives a stack without any. */
    default ItemAttributeModifiers getAttributeModifiers() {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    /** Vanilla's method of the same name, for an owner that need not be a player. */
    default void hurtAndBreak(int amount, ServerLevel level, @Nullable LivingEntity owner, Consumer<Item> onBroken) {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    /** The level in play, granted ones included. */
    default int getEnchantmentLevel(Holder<Enchantment> enchantment) {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    default boolean supportsEnchantment(Holder<Enchantment> enchantment) {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    /** Whether an enchanting table may offer the enchantment. */
    default boolean isPrimaryItemFor(Holder<Enchantment> enchantment) {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    default boolean canPerformAction(ItemAbility ability) {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    default boolean isComponentsPatchEmpty() {
        throw new AssertionError("ItemStackMixin did not apply");
    }
}
