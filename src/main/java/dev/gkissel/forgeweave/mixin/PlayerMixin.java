package dev.gkissel.forgeweave.mixin;

import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * An attack and a jump for {@code Trait#exhaustionCut}: no event tells what a player gets hungry from.
 * {@code causeFoodExhaustion} itself is no place for it, since Hunger and a blow taken go through there too.
 */
@Mixin(Player.class)
abstract class PlayerMixin {

    @ModifyArg(method = {"attack", "jumpFromGround"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;causeFoodExhaustion(F)V"))
    private float forgeweave$saveExhaustion(float exhaustion) {
        return ForgeweaveTraits.exhaustion((Player) (Object) this, exhaustion);
    }
}
