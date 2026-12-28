package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/** Tells when a screen is about to open, and lets another one take its place. */
@Mixin(Minecraft.class)
abstract class GuiMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen forgeweave$opening(Screen screen) {
        return screen == null ? null : EventBus.INSTANCE.post(new ClientEvents.ScreenEvent.Opening(screen)).getNewScreen();
    }
}
