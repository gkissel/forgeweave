package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

/** The interfaces {@code AddedMethods} works on, on the client: those the class tweaker adds an interface to. */
@Mixin(targets = {
        "net.minecraft.world.level.BlockAndTintGetter",
        "net.minecraft.client.resources.model.BakedModel",
        "net.minecraft.client.renderer.blockentity.BlockEntityRenderer"
})
interface AddedInterfaceMethodsMixin {}
