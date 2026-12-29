package dev.gkissel.forgeweave.fabric.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import dev.gkissel.forgeweave.fabric.gametest.support.Grave;

/** One that takes it as soon as the death begins, and one that stops the death. */
@Mixin(ServerPlayer.class)
abstract class EarlyGraveMixin {
    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void forgeweave$bury(DamageSource source, CallbackInfo info) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        Grave.take(self, Grave.Kind.AT_DEATH);
        if (Grave.stops(self)) {
            info.cancel();
        }
    }
}
