package dev.gkissel.forgeweave.fabric.platform.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.gkissel.forgeweave.fabric.menu.DataMenuProvider;

/** Lets our menus open. Their types ask for opening data, and some have none to send. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @ModifyVariable(method = "openMenu", at = @At("HEAD"), argsOnly = true)
    private MenuProvider forgeweave$withData(MenuProvider provider) {
        return DataMenuProvider.wrap(provider);
    }
}
