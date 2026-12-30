package dev.gkissel.forgeweave.fabric.gametest.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;

import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.fabric.gametest.support.ExplosionEvent;

/** Lets the tests count explosions. */
@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "explode", at = @At("HEAD"))
    private void forgeweave$start(CallbackInfoReturnable<Integer> info) {
        EventBus.INSTANCE.post(new ExplosionEvent.Start(level, (ServerExplosion) (Object) this));
    }
}
