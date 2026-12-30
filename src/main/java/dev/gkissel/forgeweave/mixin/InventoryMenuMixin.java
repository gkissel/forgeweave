package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/**
 * Lets shift-click move armor that {@link ReplacedGear} blocks between the hotbar and the rest. The game would
 * try the armor slot, be refused there and give up.
 */
@Mixin(InventoryMenu.class)
abstract class InventoryMenuMixin {
    @WrapOperation(method = "quickMoveStack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getEquipmentSlotForItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;"))
    private EquipmentSlot forgeweave$moveReplacedArmorAsAnItem(Player player, ItemStack stack, Operation<EquipmentSlot> original) {
        return ReplacedGear.blocks(player, stack) ? EquipmentSlot.MAINHAND : original.call(player, stack);
    }
}
