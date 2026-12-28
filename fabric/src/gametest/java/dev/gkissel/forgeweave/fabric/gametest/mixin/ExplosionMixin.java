package dev.gkissel.forgeweave.fabric.gametest.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.fabric.gametest.support.ExplosionEvent;

/** Lets the tests count explosions. */
@Mixin(Explosion.class)
abstract class ExplosionMixin {
    @Shadow
    @Final
    private Level level;

    @Inject(method = "explode", at = @At("HEAD"))
    private void forgeweave$start(CallbackInfo info) {
        EventBus.INSTANCE.post(new ExplosionEvent.Start(level, (Explosion) (Object) this));
    }
}
