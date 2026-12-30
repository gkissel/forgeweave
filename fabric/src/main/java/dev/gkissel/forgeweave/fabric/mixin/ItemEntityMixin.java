package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.item.ItemEntity;

import dev.gkissel.forgeweave.fabric.event.ItemExpireEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** A dropped item's five minutes, which a listener can make longer. */
@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {

    @Unique
    private int forgeweave$lifespan = 6000;

    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=6000"))
    private int forgeweave$lifespan(int vanilla) {
        // Another mod's number wins until a listener has given this item more time.
        return forgeweave$lifespan == 6000 ? vanilla : forgeweave$lifespan;
    }

    /** Ordinal 0 is an item with nothing in it, which goes at once. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;discard()V", ordinal = 1))
    private void forgeweave$expire(ItemEntity self, Operation<Void> original) {
        int extra = NeoForge.EVENT_BUS.post(new ItemExpireEvent(self)).getExtraLife();
        if (extra > 0) {
            forgeweave$lifespan += extra;
        } else {
            original.call(self);
        }
    }
}
