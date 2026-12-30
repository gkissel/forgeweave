package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

/** The classes {@code AddedMethods} works on, on the client: those the class tweaker adds an interface to. */
@Mixin(targets = {
        "net.minecraft.client.renderer.block.FluidModel",
        "net.minecraft.client.gui.GuiGraphicsExtractor",
        "net.minecraft.client.Minecraft",
        "net.minecraft.client.resources.language.LanguageManager",
        "net.minecraft.client.renderer.block.BlockModelRenderState",
        "net.minecraft.client.KeyMapping",
        "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen"
})
abstract class AddedMethodsMixin {}
