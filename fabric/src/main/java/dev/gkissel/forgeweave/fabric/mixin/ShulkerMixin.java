package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.monster.Shulker;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

@Mixin(Shulker.class)
abstract class ShulkerMixin {

    /** A free spot with something to hold on to is found, and nothing has changed yet. */
    @WrapOperation(method = "teleportSomewhere", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Shulker;unRide()V"))
    private void forgeweave$teleport(Shulker self, Operation<Void> original, @Cancellable CallbackInfoReturnable<Boolean> cir,
            @com.llamalad7.mixinextras.sugar.Local(name = "target") net.minecraft.core.BlockPos target) {
        if (NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderEntity(self, target.getX(), target.getY(), target.getZ())).isCanceled()) {
            cir.setReturnValue(false);
        } else {
            original.call(self);
        }
    }
}
