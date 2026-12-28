package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Lets a block that is not vanilla's {@code BeaconBeamBlock} tint a beam. */
@Mixin(BeaconBlockEntity.class)
abstract class BeaconBlockEntityMixin {

    /** Vanilla only tints for its own interface, so it is shown white glass and the colour goes in below. */
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState forgeweave$tinted(BlockState state, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos beacon,
            @Local(name = "checkPos") BlockPos at, @Share("tint") LocalRef<Integer> tint) {
        tint.set(state.getBlock() instanceof BeaconBeamBlock ? null : state.getBeaconColorMultiplier(level, at, beacon));
        return tint.get() == null ? state : Blocks.STAINED_GLASS.white().defaultBlockState();
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/DyeColor;getTextureDiffuseColor()I"))
    private static int forgeweave$tint(DyeColor color, Operation<Integer> original, @Share("tint") LocalRef<Integer> tint) {
        return tint.get() == null ? original.call(color) : tint.get();
    }
}
