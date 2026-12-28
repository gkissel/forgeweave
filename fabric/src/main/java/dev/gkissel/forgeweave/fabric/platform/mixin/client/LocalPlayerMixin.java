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

    /** A sprint goes on in a fluid one can swim in, and ends at its surface, as in water. The last call is about sinking. */
    @ModifyExpressionValue(method = "aiStep", at = {
            @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/player/LocalPlayer;isInWater()Z"),
            @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/player/LocalPlayer;isInWater()Z"),
            @At(value = "INVOKE", ordinal = 2, target = "Lnet/minecraft/client/player/LocalPlayer;isInWater()Z")})
    private boolean forgeweave$swims(boolean inWater) {
        return inWater || FluidMovement.inRunny((LocalPlayer) (Object) this);
    }

    /** Sneaking goes down in all of our fluids. */
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", ordinal = 3,
            target = "Lnet/minecraft/client/player/LocalPlayer;isInWater()Z"))
    private boolean forgeweave$goesDown(boolean inWater) {
        return inWater || FluidMovement.in((LocalPlayer) (Object) this);
    }

    @ModifyExpressionValue(method = {"aiStep", "hasEnoughImpulseToStartSprinting"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isUnderWater()Z"))
    private boolean forgeweave$dives(boolean underWater) {
        return underWater || ((LocalPlayer) (Object) this).isEyeInFluid(FluidMovement.RUNNY);
    }
}
