package dev.gkissel.forgeweave.fabric.platform.mixin;

import org.spongepowered.asm.mixin.Mixin;

/** The interfaces {@code AddedMethods} works on: those the class tweaker adds an interface to. */
@Mixin(targets = {
        "net.minecraft.world.MenuProvider",
        "net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener",
        "net.minecraft.world.level.storage.ValueOutput",
        "net.minecraft.world.level.storage.ValueInput",
        "net.minecraft.world.item.TooltipFlag",
        "net.minecraft.world.entity.Shearable"
})
interface AddedInterfaceMethodsMixin {}
