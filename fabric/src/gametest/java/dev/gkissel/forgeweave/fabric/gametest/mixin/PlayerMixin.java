package dev.gkissel.forgeweave.fabric.gametest.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts what a test's mock player drops into the world. Vanilla leaves that to {@code ServerPlayer}, NeoForge does not. */
@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("RETURN"))
    private void forgeweave$drop(ItemStack stack, boolean scatter, boolean name, CallbackInfoReturnable<ItemEntity> info) {
        Player self = (Player) (Object) this;
        if (info.getReturnValue() != null && !(self instanceof ServerPlayer) && !self.level().isClientSide) {
            self.level().addFreshEntity(info.getReturnValue());
        }
    }
}
