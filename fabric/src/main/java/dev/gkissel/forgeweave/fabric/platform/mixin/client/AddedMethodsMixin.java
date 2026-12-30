package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

/** The classes {@code AddedMethods} works on, on the client: those the class tweaker adds an interface to. */
@Mixin(targets = {
        "net.minecraft.client.resources.language.LanguageManager",
        "net.minecraft.client.KeyMapping",
        "net.minecraft.client.Minecraft",
        "net.minecraft.client.renderer.block.BlockRenderDispatcher",
        "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen"
})
abstract class AddedMethodsMixin {}
