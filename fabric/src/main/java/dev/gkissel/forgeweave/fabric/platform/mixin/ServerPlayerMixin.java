package dev.gkissel.forgeweave.fabric.platform.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;

import dev.gkissel.forgeweave.fabric.menu.DataMenuProvider;

/** Lets our menus send their opening data. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @ModifyVariable(method = "openMenu", at = @At("HEAD"), argsOnly = true)
    private MenuProvider forgeweave$withData(MenuProvider provider) {
        return DataMenuProvider.wrap(provider);
    }
}
