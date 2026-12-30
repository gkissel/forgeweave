package dev.gkissel.forgeweave.mixin;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.item.StoredAttributes;
import dev.gkissel.forgeweave.tool.ReplacedGear;

/**
 * Keeps a mod that puts back the attributes it read from fixing them on the stack ({@link StoredAttributes#toStore}),
 * and makes a click with gear that {@link ReplacedGear} blocks pass on to the other hand, as an empty hand's does.
 */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {

    @ModifyVariable(method = "set(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Object forgeweave$ownAttributes(Object value, DataComponentType<?> type) {
        return type == DataComponents.ATTRIBUTE_MODIFIERS
                ? StoredAttributes.toStore((ItemStack) (Object) this, (ItemAttributeModifiers) value) : value;
    }

    /** Drawing, loading, firing, charging a spear, raising a shield and putting armor on. */
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void forgeweave$replacedGearIsNotUsed(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback) {
        if (ReplacedGear.blocks(player, (ItemStack) (Object) this)) {
            callback.setReturnValue(InteractionResult.PASS);
        }
    }

    /** Stripping, scraping, tilling, paths and dousing. */
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void forgeweave$replacedGearIsNotUsedOnBlocks(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback) {
        if (ReplacedGear.blocks(context.getPlayer(), (ItemStack) (Object) this)) {
            callback.setReturnValue(InteractionResult.PASS);
        }
    }
}
