package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.player.LocalPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets a player sprint through the fluids of ours that can be swum in, as through water. */
@Mixin(LocalPlayer.class)
abstract class SwimSprintMixin {
    @ModifyExpressionValue(method = "shouldStopSwimSprinting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isInWater()Z"))
    private boolean forgeweave$keepsSwimming(boolean inWater) {
        return inWater || ((LocalPlayer) (Object) this).isInSwimmableFluid();
    }

    @ModifyExpressionValue(method = "canStartSprinting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUnderWater()Z"))
    private boolean forgeweave$startsSwimming(boolean underWater) {
        return underWater || ((LocalPlayer) (Object) this).isEyeInSwimmableFluid();
    }

    /** As in water, there is no sprint while the head is out. */
    @ModifyExpressionValue(method = "isSprintingPossible", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isInShallowWater()Z"))
    private boolean forgeweave$isShallow(boolean shallowWater) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        return shallowWater || self.isInSwimmableFluid() && !self.isEyeInSwimmableFluid();
    }
}
