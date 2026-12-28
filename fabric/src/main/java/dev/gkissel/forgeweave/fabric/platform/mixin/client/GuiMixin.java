package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.client.VanillaGuiLayers;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/** Lets a listener draw another crosshair. */
@Mixin(Gui.class)
abstract class GuiMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void forgeweave$crosshair(GuiGraphics graphics, DeltaTracker delta, CallbackInfo info) {
        if (EventBus.INSTANCE.post(new ClientEvents.RenderGuiLayerEvent.Pre(VanillaGuiLayers.CROSSHAIR, graphics)).isCanceled()) {
            info.cancel();
        }
    }
}
