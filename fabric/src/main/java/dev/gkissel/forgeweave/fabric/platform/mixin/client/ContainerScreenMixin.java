package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.client.TooltipLines;

/** What is drawn over an item in a slot, and its tooltip. */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin {
    @Inject(method = "renderSlot", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"))
    private void forgeweave$drawOver(GuiGraphics graphics, Slot slot, CallbackInfo info, @Local(ordinal = 0) ItemStack stack, @Local String count) {
        ((AbstractContainerScreen<?>) (Object) this).renderSlotContents(graphics, stack, slot, count);
    }

    @ModifyReturnValue(method = "getTooltipFromContainerItem", at = @At("RETURN"))
    private List<Component> forgeweave$wrap(List<Component> lines, ItemStack stack) {
        return TooltipLines.wrap(lines, stack);
    }
}
