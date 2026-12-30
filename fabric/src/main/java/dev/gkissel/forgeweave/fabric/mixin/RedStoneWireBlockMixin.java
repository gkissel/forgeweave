package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import javax.annotation.Nullable;

/** Lets dust point at blocks that take a signal without giving one. */
@Mixin(RedStoneWireBlock.class)
abstract class RedStoneWireBlockMixin {
    @ModifyReturnValue(method = "shouldConnectTo(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z", at = @At("RETURN"))
    private static boolean forgeweave$connects(boolean connects, BlockState state, @Nullable Direction side) {
        return connects || side != null && state.getBlock().canConnectRedstone(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side);
    }
}
