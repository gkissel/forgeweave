package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;

import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.fabric.fluid.FluidMovement;

/** Tells when the movement keys were read. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Shadow
    public Input input;

    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/Input;tick(ZF)V", shift = At.Shift.AFTER))
    private void forgeweave$input(CallbackInfo info) {
        EventBus.INSTANCE.post(new ClientEvents.MovementInputUpdateEvent((LocalPlayer) (Object) this, input));
    }

    /** In a fluid one can swim in, a sprint goes on and ends at the surface, and sneaking goes down, as in water. */
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isInWater()Z"))
    private boolean forgeweave$swims(boolean inWater) {
        return inWater || FluidMovement.inRunny((LocalPlayer) (Object) this);
    }

    @ModifyExpressionValue(method = {"aiStep", "hasEnoughImpulseToStartSprinting"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isUnderWater()Z"))
    private boolean forgeweave$dives(boolean underWater) {
        return underWater || ((LocalPlayer) (Object) this).isEyeInFluid(FluidMovement.RUNNY);
    }
}
