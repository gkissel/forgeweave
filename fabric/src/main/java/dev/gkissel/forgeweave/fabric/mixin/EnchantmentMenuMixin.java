package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.EnchantmentLevelSetEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

@Mixin(EnchantmentMenu.class)
abstract class EnchantmentMenuMixin {

    @WrapOperation(method = "lambda$slotsChanged$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getEnchantmentCost(Lnet/minecraft/util/RandomSource;IILnet/minecraft/world/item/ItemStack;)I"))
    private int forgeweave$rowCost(RandomSource random, int row, int bookshelves, ItemStack stack, Operation<Integer> original,
            @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
        int cost = original.call(random, row, bookshelves, stack);
        return NeoForge.EVENT_BUS.post(new EnchantmentLevelSetEvent(level, pos, row, bookshelves, stack, cost < row + 1 ? 0 : cost))
                .getEnchantLevel();
    }
}
