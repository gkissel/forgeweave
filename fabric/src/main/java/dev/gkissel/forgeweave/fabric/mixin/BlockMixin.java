package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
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

    @Shadow
    public abstract float getBounceRestitution();

    /** The one overload every other one, and every player, ends in. */
    @WrapMethod(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V")
    private static void forgeweave$drops(BlockState state, Level level, BlockPos pos, @Nullable BlockEntity blockEntity,
            @Nullable Entity breaker, ItemStack tool, Operation<Void> original) {
        if (!(level instanceof ServerLevel server)) {
            original.call(state, level, pos, blockEntity, breaker, tool);
            return;
        }
        GameHooks.blockDrops(server, pos, state, blockEntity, breaker, tool,
                () -> original.call(state, level, pos, blockEntity, breaker, tool),
                amount -> ((BlockMixin) (Object) state.getBlock()).popExperience(server, pos, amount));
    }

    @WrapOperation(method = "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean forgeweave$holdItem(Level level, Entity entity, Operation<Boolean> original) {
        return entity instanceof ItemEntity item && GameHooks.holdBlockDrop(item) || original.call(level, entity);
    }

    @Inject(method = "popExperience", at = @At("HEAD"), cancellable = true)
    private void forgeweave$holdExperience(ServerLevel level, BlockPos pos, int amount, CallbackInfo ci) {
        if (GameHooks.holdBlockExperience(amount)) {
            ci.cancel();
        }
    }

    // ---------------------------------------------------------------- what a plain block answers

    @Override
    @Nullable
    public Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        return (Object) this instanceof BeaconBeamBlock beam ? beam.getColor() : null;
    }

    @Override
    public float getBounceRestitution(Level level, BlockPos pos, BlockState state, Entity entity) {
        return getBounceRestitution();
    }

    @Override
    public boolean isStickyBlock(BlockState state) {
        return state.is(Blocks.SLIME_BLOCK) || state.is(Blocks.HONEY_BLOCK);
    }
}
