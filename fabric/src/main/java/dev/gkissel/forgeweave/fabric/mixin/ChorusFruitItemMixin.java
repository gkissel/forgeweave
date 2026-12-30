package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ChorusFruitItem;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

@Mixin(ChorusFruitItem.class)
abstract class ChorusFruitItemMixin {
    /** One refusal ends the tries, and the fruit then has no cooldown. */
    @WrapOperation(method = "finishUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;randomTeleport(DDDZ)Z"))
    private boolean forgeweave$teleport(LivingEntity eater, double x, double y, double z, boolean effects, Operation<Boolean> original,
            @Local(ordinal = 1) ItemStack left, @Cancellable CallbackInfoReturnable<ItemStack> cir) {
        EntityTeleportEvent event = NeoForge.EVENT_BUS.post(new EntityTeleportEvent.ChorusFruit(eater, x, y, z));
        if (event.isCanceled()) {
            cir.setReturnValue(left);
            return false;
        }
        return original.call(eater, event.getTargetX(), event.getTargetY(), event.getTargetZ(), effects);
    }
}
