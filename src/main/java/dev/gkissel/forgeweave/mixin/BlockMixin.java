package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/** A mined block for {@code Trait#exhaustionCut}, see {@link PlayerMixin}. */
@Mixin(Block.class)
abstract class BlockMixin {

    @WrapOperation(method = "playerDestroy", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"))
    private void forgeweave$saveExhaustion(ServerPlayer player, float exhaustion, Operation<Void> original) {
        original.call(player, ForgeweaveTraits.exhaustion(player, exhaustion));
    }
}
