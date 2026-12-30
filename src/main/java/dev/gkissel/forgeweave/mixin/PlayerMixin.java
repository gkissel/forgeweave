package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * An attack and a jump for {@code Trait#exhaustionCut}: no event tells what a player gets hungry from.
 * {@code causeFoodExhaustion} itself is no place for it, since Hunger and a blow taken go through there too.
 *
 * <p>Here and in {@link ServerPlayerMixin} and {@link BlockMixin} the call is wrapped, which stacks with
 * whatever another mod does to it, and {@code require = 0} lets the game start without the trait if one takes
 * the call away. {@code HeldAndWornPairGameTests} checks every one of them.
 */
@Mixin(Player.class)
abstract class PlayerMixin {

    @WrapOperation(method = {"attack", "jumpFromGround"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;causeFoodExhaustion(F)V"))
    private void forgeweave$saveExhaustion(Player player, float exhaustion, Operation<Void> original) {
        original.call(player, ForgeweaveTraits.exhaustion(player, exhaustion));
    }
}
