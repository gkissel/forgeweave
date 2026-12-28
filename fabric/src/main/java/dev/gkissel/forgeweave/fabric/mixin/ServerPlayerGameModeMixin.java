package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.PlayerInteractEvent;
import dev.gkissel.forgeweave.fabric.item.ClickHooks;

/** The server's half of a click on a block or with an item. {@code MultiPlayerGameModeMixin} is the client's. */
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {

    /** After the check that the block is switched on in this world. */
    @Inject(method = "useItemOn", cancellable = true, at = @At(value = "FIELD", ordinal = 0,
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;gameModeForPlayer:Lnet/minecraft/world/level/GameType;"))
    private void forgeweave$clickBlock(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir, @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        PlayerInteractEvent.RightClickBlock event = ClickHooks.clickBlock(player, hand, hit);
        shared.set(event);
        if (event.isCanceled()) {
            cir.setReturnValue(event.getCancellationResult());
        }
    }

    /** The item's word before the block's. Spectators and block entities they may open are already dealt with. */
    @Inject(method = "useItemOn", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/server/level/ServerPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private void forgeweave$useFirst(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir, @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        InteractionResult first = ClickHooks.useFirst(shared.get(), stack, new UseOnContext(player, hand, hit));
        if (first != InteractionResult.PASS) {
            cir.setReturnValue(first);
        }
    }

    @ModifyVariable(method = "useItemOn", at = @At("STORE"), ordinal = 1)
    private boolean forgeweave$skipBlock(boolean skip, @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        return ClickHooks.skipBlock(shared.get(), skip);
    }

    /** Behaves like an empty hand when a listener left the item out. */
    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 2))
    private boolean forgeweave$skipItem(ItemStack stack, Operation<Boolean> original,
            @Share("click") LocalRef<PlayerInteractEvent.RightClickBlock> shared) {
        return shared.get() != null && shared.get().getUseItem() == TriState.FALSE || original.call(stack);
    }

    @WrapOperation(method = "useItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;"))
    private InteractionResultHolder<ItemStack> forgeweave$clickItem(ItemStack stack, Level level, Player player, InteractionHand hand,
            Operation<InteractionResultHolder<ItemStack>> original, @Cancellable CallbackInfoReturnable<InteractionResult> cir) {
        PlayerInteractEvent.RightClickItem event = GameHooks.clickItem(player, hand);
        if (event.isCanceled()) {
            cir.setReturnValue(event.getCancellationResult());
            return InteractionResultHolder.pass(stack);
        }
        return original.call(stack, level, player, hand);
    }
}
