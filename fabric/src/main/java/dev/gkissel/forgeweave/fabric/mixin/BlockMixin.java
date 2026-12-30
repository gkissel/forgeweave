package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import javax.annotation.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.item.IBlockExtension;

/** Holds a broken block's items and experience back until the event about them is over, and adds the block-side methods. */
@Mixin(Block.class)
abstract class BlockMixin implements IBlockExtension {

    @Shadow
    protected abstract void popExperience(ServerLevel level, BlockPos pos, int amount);

    /** The one overload every other one ends in. */
    @WrapMethod(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V")
    private static void forgeweave$drops(BlockState state, Level level, BlockPos pos, @Nullable BlockEntity blockEntity,
            @Nullable Entity breaker, ItemStack tool, Operation<Void> original) {
        if (!(level instanceof ServerLevel server)) {
            original.call(state, level, pos, blockEntity, breaker, tool);
            return;
        }
        GameHooks.blockDrops(server, pos, state, blockEntity, breaker, tool, true,
                () -> original.call(state, level, pos, blockEntity, breaker, tool),
                amount -> ((BlockMixin) (Object) state.getBlock()).popExperience(server, pos, amount));
    }

    @WrapMethod(method = "playerDestroy")
    private void forgeweave$playerDrops(Level level, Player player, BlockPos pos, BlockState state,
            @Nullable BlockEntity blockEntity, ItemStack tool, Operation<Void> original) {
        if (level instanceof ServerLevel server) {
            GameHooks.blockDrops(server, pos, state, blockEntity, player, tool, false,
                    () -> original.call(level, player, pos, state, blockEntity, tool), amount -> popExperience(server, pos, amount));
        } else {
            original.call(level, player, pos, state, blockEntity, tool);
        }
    }

    @Inject(method = "popExperience", at = @At("HEAD"), cancellable = true)
    private void forgeweave$holdExperience(ServerLevel level, BlockPos pos, int amount, CallbackInfo ci) {
        if (GameHooks.holdExperience(amount)) {
            ci.cancel();
        }
    }

    // ---------------------------------------------------------------- what a plain block answers

    @Override
    @Nullable
    public Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        return (Object) this instanceof BeaconBeamBlock beam ? (Integer) beam.getColor().getTextureDiffuseColor() : null;
    }

    @Override
    public boolean isStickyBlock(BlockState state) {
        return state.is(Blocks.SLIME_BLOCK) || state.is(Blocks.HONEY_BLOCK);
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return false;
    }

    @Override
    public void onBlockStateChange(LevelReader level, BlockPos pos, BlockState before, BlockState after) {
        if ((Object) this instanceof IBlockExtension.Watcher watcher) {
            watcher.changed(level, pos, before, after);
        }
    }
}
