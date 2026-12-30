package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/**
 * A block broken with a tool that {@link ReplacedGear} blocks is broken by hand: the loot table sees no tool, so
 * Fortune and Silk Touch do nothing, and the tool does not wear.
 */
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    @WrapOperation(method = {"destroyBlock", "handleBlockBreakAction"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack forgeweave$breakByHand(ServerPlayer player, Operation<ItemStack> original) {
        return ReplacedGear.usable(player, original.call(player));
    }
}
