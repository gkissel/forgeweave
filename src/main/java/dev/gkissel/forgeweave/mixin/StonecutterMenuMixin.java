package dev.gkissel.forgeweave.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.block.SearedLook;

/**
 * Makes the stonecutter start over when a block is swapped for the same one in another {@link SearedLook}.
 * Vanilla only does that when the item changes, so Seared Bricks put in place of Nether ones would still cut
 * into Nether slabs. NeoForge has no event here.
 *
 * <p>Forgetting the item it last saw is enough: vanilla then treats the block as a new one, clears the
 * choice and lists the recipes again. Nothing changes for any other item.
 */
@Mixin(StonecutterMenu.class)
abstract class StonecutterMenuMixin {
    @Shadow
    private ItemStack input;

    @Shadow
    @Final
    private Slot inputSlot;

    @Inject(method = "slotsChanged", at = @At("HEAD"))
    private void forgeweave$startOverOnAnotherLook(Container container, CallbackInfo callback) {
        ItemStack now = inputSlot.getItem();
        if (now.is(input.getItem()) && SearedLook.of(now) != SearedLook.of(input)) {
            input = ItemStack.EMPTY;
        }
    }
}
