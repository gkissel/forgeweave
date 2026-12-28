package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;

import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/** Tells when the movement keys were read. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Shadow
    public Input input;

    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/Input;tick(ZF)V", shift = At.Shift.AFTER))
    private void forgeweave$input(CallbackInfo info) {
        EventBus.INSTANCE.post(new ClientEvents.MovementInputUpdateEvent((LocalPlayer) (Object) this, input));
    }
}
