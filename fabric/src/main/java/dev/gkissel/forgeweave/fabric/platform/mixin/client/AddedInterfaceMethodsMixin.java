package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

/** The interfaces {@code AddedMethods} works on, on the client: those the class tweaker adds an interface to. */
@Mixin(targets = {
        "net.minecraft.client.renderer.block.BlockAndTintGetter",
        "net.minecraft.client.renderer.block.dispatch.BlockStateModel",
        "net.minecraft.client.renderer.block.dispatch.BlockStateModelPart",
        "net.minecraft.client.renderer.blockentity.BlockEntityRenderer"
})
interface AddedInterfaceMethodsMixin {}
