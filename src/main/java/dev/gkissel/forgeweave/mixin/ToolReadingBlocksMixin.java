package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.DoublePlantBlock;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/**
 * The blocks that look at the player's tool on their own when they break: any tool shatters a decorated pot. Not
 * one that {@link ReplacedGear} blocks.
 */
@Mixin({DecoratedPotBlock.class, DoublePlantBlock.class})
abstract class ToolReadingBlocksMixin {
    @WrapOperation(method = "playerWillDestroy", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack forgeweave$breakByHand(Player player, Operation<ItemStack> original) {
        return ReplacedGear.usable(player, original.call(player));
    }
}
