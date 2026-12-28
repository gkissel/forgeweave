package dev.gkissel.forgeweave.fabric.mixin;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.item.Tilling;

/** See {@link Tilling}. */
@Mixin(HoeItem.class)
abstract class HoeItemMixin {
    @ModifyReturnValue(method = "changeIntoState", at = @At("RETURN"))
    private static Consumer<UseOnContext> forgeweave$tilling(Consumer<UseOnContext> tilling, BlockState result) {
        return new Tilling(result, null, tilling);
    }

    @ModifyReturnValue(method = "changeIntoStateAndDropItem", at = @At("RETURN"))
    private static Consumer<UseOnContext> forgeweave$tillingWithDrop(Consumer<UseOnContext> tilling, BlockState result, ItemLike drop) {
        return new Tilling(result, drop, tilling);
    }
}
