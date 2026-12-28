package dev.gkissel.forgeweave.fabric.item;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;

/** Added to {@code ItemStack}, where {@code ItemStackMixin} answers. */
public interface ItemStackExtension {

    /** The modifiers that count: the stack's own component, or what its item gives a stack without any. */
    default ItemAttributeModifiers getAttributeModifiers() {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    /** Vanilla's method of the same name, for an owner that need not be a player. */
    default void hurtAndBreak(int amount, ServerLevel level, @Nullable LivingEntity owner, Consumer<ItemStack> onBroken) {
        throw new AssertionError("ItemStackMixin did not apply");
    }

    default int getEnchantmentLevel(Holder<Enchantment> enchantment) {
        ItemStack self = (ItemStack) (Object) this;
        return self.getItem().getEnchantmentLevel(self, enchantment);
    }

    default boolean supportsEnchantment(Holder<Enchantment> enchantment) {
        ItemStack self = (ItemStack) (Object) this;
        return self.getItem().supportsEnchantment(self, enchantment);
    }

    /** Whether an enchanting table may offer the enchantment. */
    default boolean isPrimaryItemFor(Holder<Enchantment> enchantment) {
        return supportsEnchantment(enchantment) && enchantment.value().isPrimaryItem((ItemStack) (Object) this);
    }

    default boolean canPerformAction(ItemAbility ability) {
        ItemStack self = (ItemStack) (Object) this;
        return self.getItem().canPerformAction(self, ability);
    }

    default boolean isComponentsPatchEmpty() {
        throw new AssertionError("ItemStackMixin did not apply");
    }
}
