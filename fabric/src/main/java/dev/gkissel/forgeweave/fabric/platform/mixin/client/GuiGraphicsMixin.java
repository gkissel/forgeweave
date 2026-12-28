package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.client.TooltipLines;

/** The tooltip of an item a screen draws without a slot. {@link ContainerScreenMixin} has the ones in slots. */
@Mixin(GuiGraphics.class)
abstract class GuiGraphicsMixin {
    @ModifyExpressionValue(method = "renderTooltip(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;getTooltipFromItem("
                    + "Lnet/minecraft/client/Minecraft;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private List<Component> forgeweave$wrap(List<Component> lines, @Local(argsOnly = true) ItemStack stack) {
        return TooltipLines.wrap(lines, stack);
    }
}
