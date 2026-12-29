package dev.gkissel.forgeweave.fabric.platform.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.fabric.event.ItemTooltipEvent;

/** Tells when an item's tooltip is written. Fabric has a callback for this, but only on a client. */
@Mixin(ItemStack.class)
abstract class ItemStackTooltipMixin {
    @Inject(method = "getTooltipLines", at = @At("RETURN"))
    private void forgeweave$tooltip(Item.TooltipContext context, Player player, TooltipFlag flags,
            CallbackInfoReturnable<List<Component>> info) {
        // A hidden tooltip comes back as a list that cannot change, and has nothing to change either.
        if (!info.getReturnValue().isEmpty()) {
            EventBus.INSTANCE.post(new ItemTooltipEvent((ItemStack) (Object) this, context, flags, info.getReturnValue()));
        }
    }
}
