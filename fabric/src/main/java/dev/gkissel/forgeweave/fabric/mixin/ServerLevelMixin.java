package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.event.EntityTickEvent;
import dev.gkissel.forgeweave.fabric.event.FabricCallbacks;
import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** Holds drops back while an event about them is due, and announces entity ticks. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void forgeweave$holdDrop(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (GameHooks.holdItem(entity)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "addEntity", at = @At("HEAD"), cancellable = true)
    private void forgeweave$replaceItem(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (FabricCallbacks.replaced(entity, (ServerLevel) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void forgeweave$entityTick(Entity entity, Operation<Void> original) {
        if (!NeoForge.EVENT_BUS.hasListeners(EntityTickEvent.Pre.class)
                || !NeoForge.EVENT_BUS.post(new EntityTickEvent.Pre(entity)).isCanceled()) {
            original.call(entity);
        }
    }
}
