package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import dev.gkissel.forgeweave.fabric.event.EntityTickEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** An entity's tick comes in two calls. The event is before both, and a cancel skips both. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {

    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;commonTick()V"))
    private void forgeweave$entityTick(Entity entity, Operation<Void> original, @Share("skip") LocalBooleanRef skip) {
        skip.set(NeoForge.EVENT_BUS.hasListeners(EntityTickEvent.Pre.class)
                && NeoForge.EVENT_BUS.post(new EntityTickEvent.Pre(entity)).isCanceled());
        if (!skip.get()) {
            original.call(entity);
        }
    }

    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void forgeweave$entityTickOn(Entity entity, Operation<Void> original, @Share("skip") LocalBooleanRef skip) {
        if (!skip.get()) {
            original.call(entity);
        }
    }
}
