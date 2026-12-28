package dev.gkissel.forgeweave.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.event.PlayerXpEvent;

@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {

    /** Vanilla's blocks go through {@code Block.popExperience}. This catches a mod that pays out for one itself. */
    @Inject(method = "award", at = @At("HEAD"), cancellable = true)
    private static void forgeweave$hold(ServerLevel level, Vec3 pos, int amount, CallbackInfo ci) {
        if (GameHooks.holdExperience(amount)) {
            ci.cancel();
        }
    }

    /** The player may take it, and nothing has been taken yet. */
    @Inject(method = "playerTouch", cancellable = true, at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/player/Player;takeXpDelay:I"))
    private void forgeweave$pickUp(Player player, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new PlayerXpEvent.PickupXp(player, (ExperienceOrb) (Object) this)).isCanceled()) {
            ci.cancel();
        }
    }
}
