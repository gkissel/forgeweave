package dev.gkissel.forgeweave.fabric.mixin;

import java.util.Map;
import java.util.TreeMap;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;

/**
 * Soulbound pieces are out of the inventory while their player dies. On NeoForge it is enough to take them out
 * of the drops. Here a graves mod takes the inventory itself, some as soon as {@code die} begins, and would take
 * them along. They are back in their slots afterwards, also when a mod stops the death, and
 * {@code ForgeweaveModifiers#onPlayerClone} hands them to the player who respawns.
 */
@Mixin(ServerPlayer.class)
abstract class SoulboundMixin {

    @WrapMethod(method = "die")
    private void forgeweave$keepSoulbound(DamageSource source, Operation<Void> original) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        Inventory inventory = self.getInventory();
        Map<Integer, ItemStack> kept = new TreeMap<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            // Curse of Vanishing destroys a soulbound tool on NeoForge too.
            if (forgeweave$isSoulbound(stack) && !EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
                kept.put(slot, stack);
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
        try {
            original.call(source);
        } finally {
            kept.forEach((slot, stack) -> {
                if (inventory.getItem(slot).isEmpty()) {
                    inventory.setItem(slot, stack);
                } else if (!inventory.add(stack)) {
                    self.level().addFreshEntity(new ItemEntity(self.level(), self.getX(), self.getY(), self.getZ(), stack));
                }
            });
        }
    }

    private static boolean forgeweave$isSoulbound(ItemStack stack) {
        return ForgeweaveModifiers.of(stack).stream().anyMatch(entry -> entry.id().toString().equals("forgeweave:soulbound"));
    }
}
