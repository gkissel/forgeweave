package dev.gkissel.forgeweave.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;

import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.event.PlayerXpEvent;

@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {

    /** The player may take it, and nothing has been taken yet. */
    @Inject(method = "playerTouch", cancellable = true, at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/player/Player;takeXpDelay:I"))
    private void forgeweave$pickUp(Player player, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new PlayerXpEvent.PickupXp(player, (ExperienceOrb) (Object) this)).isCanceled()) {
            ci.cancel();
        }
    }
}
