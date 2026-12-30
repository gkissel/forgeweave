package dev.gkissel.forgeweave.mixin;

import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/** The way in for {@code Trait#exhaustionCut}: no event tells that a player is about to get hungrier. */
@Mixin(Player.class)
abstract class PlayerMixin {

    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float forgeweave$saveExhaustion(float exhaustion) {
        return ForgeweaveTraits.exhaustion((Player) (Object) this, exhaustion);
    }
}
