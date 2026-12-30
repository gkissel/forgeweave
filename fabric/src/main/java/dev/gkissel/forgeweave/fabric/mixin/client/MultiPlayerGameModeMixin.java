package dev.gkissel.forgeweave.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.PlayerInteractEvent;
import dev.gkissel.forgeweave.fabric.item.ClickHooks;

/**
 * The client's half of {@code ServerPlayerGameModeMixin}. Both hooks sit inside the prediction, so the
 * click still reaches the server when the client refuses it, and the server makes up its own mind. Fabric
 * API's {@code UseBlockCallback} cannot do that: its answers that end the click on the client either keep
 * it from the server or swing the arm.
 */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {

    @Inject(method = "performUseItemOn", at = @At("HEAD"), cancellable = true)
    private void forgeweave$clickBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir, @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        PlayerInteractEvent.RightClickBlock event = ClickHooks.clickBlock(player, hand, hit);
        shared.set(event);
        if (event.isCanceled()) {
            cir.setReturnValue(event.getCancellationResult());
        }
    }

    @Inject(method = "performUseItemOn", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private void forgeweave$useFirst(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir, @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        InteractionResult first = ClickHooks.useFirst(shared.get(), player.getItemInHand(hand), new UseOnContext(player, hand, hit));
        if (first != InteractionResult.PASS) {
            cir.setReturnValue(first);
        }
    }

    @ModifyVariable(method = "performUseItemOn", at = @At("STORE"), ordinal = 1)
    private boolean forgeweave$skipBlock(boolean skip, @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        return ClickHooks.skipBlock(shared.get(), skip);
    }

    @WrapOperation(method = "performUseItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 2))
    private boolean forgeweave$skipItem(ItemStack stack, Operation<Boolean> original,
            @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        return shared.get() != null && shared.get().getUseItem() == TriState.FALSE || original.call(stack);
    }

    @WrapOperation(method = "method_41929", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;"))
    private InteractionResultHolder<ItemStack> forgeweave$clickItem(ItemStack stack, Level level, Player player, InteractionHand hand,
            Operation<InteractionResultHolder<ItemStack>> original) {
        PlayerInteractEvent.RightClickItem event = GameHooks.clickItem(player, hand);
        return event.isCanceled() ? new InteractionResultHolder<>(event.getCancellationResult(), stack) : original.call(stack, level, player, hand);
    }

    /** A click on a place on an entity. The server has been told by now. */
    @WrapOperation(method = "interactAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;interactAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult forgeweave$clickEntityAt(Entity target, Player player, Vec3 where, InteractionHand hand,
            Operation<InteractionResult> original) {
        return GameHooks.clickEntityAt(player, target, hand, () -> original.call(target, player, where, hand));
    }
}
