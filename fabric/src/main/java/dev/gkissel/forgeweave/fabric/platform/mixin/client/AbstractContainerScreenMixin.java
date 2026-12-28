package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.client.TooltipWrap;

/** Lets a screen draw over the stack in a slot, and wraps the tooltips of slots. */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
    @Inject(method = "extractSlot", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lnet/minecraft/client/gui/"
            + "GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"))
    private void forgeweave$overStack(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo info,
            @Local(name = "itemStack") ItemStack stack, @Local(name = "itemCount") String count) {
        ((AbstractContainerScreen<?>) (Object) this).renderSlotContents(graphics, stack, slot, count);
    }

    @ModifyExpressionValue(method = "extractTooltip", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/"
            + "AbstractContainerScreen;getTooltipFromContainerItem(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private List<Component> forgeweave$wrap(List<Component> lines, @Local ItemStack stack) {
        return TooltipWrap.wrap(lines, stack);
    }
}
