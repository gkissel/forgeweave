package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * Checks a block against the type a block entity says it has, rather than the one its constructor was given.
 * The Wooden Hopper extends the game's hopper, whose constructor names the game's own type.
 */
@Mixin(BlockEntity.class)
abstract class BlockEntityMixin {
    @ModifyExpressionValue(method = "isValidBlockState", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/block/entity/BlockEntity;type:Lnet/minecraft/world/level/block/entity/BlockEntityType;"))
    private BlockEntityType<?> forgeweave$ownType(BlockEntityType<?> type) {
        return ((BlockEntity) (Object) this).getType();
    }
}
