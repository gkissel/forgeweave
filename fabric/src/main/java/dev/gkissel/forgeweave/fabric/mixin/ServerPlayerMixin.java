package dev.gkissel.forgeweave.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import dev.gkissel.forgeweave.fabric.event.GameHooks;

/** A server player's death does not go through {@code Player.die}. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void forgeweave$die(DamageSource source, CallbackInfo ci) {
        if (GameHooks.death((ServerPlayer) (Object) this, source)) {
            ci.cancel();
        }
    }
}
