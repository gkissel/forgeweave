package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;

import dev.gkissel.forgeweave.fabric.event.MiningTarget;

/** Tells the mining speed hook where the block is, which vanilla leaves out of that question. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {

    @WrapMethod(method = "getDestroyProgress")
    private float forgeweave$whichBlock(Player player, BlockGetter level, BlockPos pos, Operation<Float> original) {
        MiningTarget miner = (MiningTarget) player;
        BlockPos before = miner.forgeweave$mine(pos);
        try {
            return original.call(player, level, pos);
        } finally {
            miner.forgeweave$mine(before);
        }
    }
}
