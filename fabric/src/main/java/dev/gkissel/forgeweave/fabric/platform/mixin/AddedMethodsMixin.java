package dev.gkissel.forgeweave.fabric.platform.mixin;

import org.spongepowered.asm.mixin.Mixin;

/** The classes {@code AddedMethods} works on: those the class tweaker adds an interface to. */
@Mixin(targets = {
        "net.minecraft.world.level.Level",
        "net.minecraft.world.level.block.entity.BlockEntity",
        "net.minecraft.world.entity.player.Player",
        "net.minecraft.world.entity.Entity",
        "net.minecraft.world.entity.item.ItemEntity",
        "net.minecraft.world.entity.EntityFluidInteraction",
        "net.minecraft.world.level.material.Fluid",
        "net.minecraft.world.level.material.FluidState",
        "net.minecraft.world.item.crafting.Ingredient",
        "net.minecraft.server.network.ServerGamePacketListenerImpl",
        "net.minecraft.world.item.crafting.ShapelessRecipe",
        "net.minecraft.world.inventory.Slot",
        "net.minecraft.world.level.biome.Biome",
        "net.minecraft.world.item.Item",
        "net.minecraft.world.item.Item$Properties",
        "net.minecraft.world.item.component.ItemContainerContents",
        "net.minecraft.world.item.ItemStack",
        "net.minecraft.world.level.block.Block",
        "net.minecraft.world.level.block.state.BlockState",
        "net.minecraft.world.item.crafting.RecipeManager",
        "net.minecraft.network.Connection"
})
abstract class AddedMethodsMixin {}
