package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;

import javax.annotation.Nullable;

/** Tells when a screen is about to open and when the attack key is about to do something. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow
    @Nullable
    public LocalPlayer player;
    @Shadow
    @Nullable
    public HitResult hitResult;

    /** Another screen can take the place of the one that is about to open. */
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen forgeweave$opening(Screen screen) {
        return screen == null ? null : EventBus.INSTANCE.post(new ClientEvents.ScreenEvent.Opening(screen)).getNewScreen();
    }

    /** Past every check that could still refuse the click. */
    @Inject(method = "startAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/HitResult;getType()Lnet/minecraft/world/phys/HitResult$Type;"),
            cancellable = true)
    private void forgeweave$attack(CallbackInfoReturnable<Boolean> info) {
        if (!forgeweave$mayAttack()) {
            info.setReturnValue(hitResult.getType() == HitResult.Type.BLOCK);
        }
    }

    /** The key is held on a block, which goes on being mined. */
    @WrapOperation(method = "continueAttack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;continueDestroyBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"))
    private boolean forgeweave$mine(MultiPlayerGameMode mode, BlockPos pos, Direction side, Operation<Boolean> original) {
        return forgeweave$mayAttack() && original.call(mode, pos, side);
    }

    @Unique
    private boolean forgeweave$mayAttack() {
        ClientEvents.InputEvent.InteractionKeyMappingTriggered event =
                EventBus.INSTANCE.post(new ClientEvents.InputEvent.InteractionKeyMappingTriggered());
        if (event.isCanceled() && event.shouldSwingHand()) {
            player.swing(InteractionHand.MAIN_HAND);
        }
        return !event.isCanceled();
    }
}
