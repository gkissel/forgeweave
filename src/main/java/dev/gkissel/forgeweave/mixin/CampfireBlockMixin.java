package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CampfireBlock;

import net.neoforged.neoforge.common.ItemAbility;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** The campfire itself looks for the shovel that puts it out. One that {@link ReplacedGear} blocks does not. */
@Mixin(CampfireBlock.class)
abstract class CampfireBlockMixin {
    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canPerformAction(Lnet/neoforged/neoforge/common/ItemAbility;)Z"))
    private boolean forgeweave$replacedShovelDousesNothing(ItemStack stack, ItemAbility ability, Operation<Boolean> original,
            @Local(argsOnly = true) Player player) {
        return original.call(stack, ability) && !ReplacedGear.blocks(player, stack);
    }
}
