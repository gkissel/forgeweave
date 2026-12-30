package dev.gkissel.forgeweave.mixin;

import net.minecraft.server.level.ServerPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/** Sprinting and swimming for {@code Trait#exhaustionCut}, see {@link PlayerMixin}. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {

    @ModifyArg(method = "checkMovementStatistics",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"))
    private float forgeweave$saveExhaustion(float exhaustion) {
        return ForgeweaveTraits.exhaustion((ServerPlayer) (Object) this, exhaustion);
    }
}
