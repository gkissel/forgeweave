package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import dev.gkissel.forgeweave.fabric.event.ItemExpireEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.item.ItemLifespan;

/** A dropped item's five minutes, which its class can change and a listener can make longer. */
@Mixin(ItemEntity.class)
abstract class ItemEntityMixin implements ItemLifespan {

    @Unique
    private int forgeweave$lifespan = VANILLA;

    @Override
    public int forgeweave$getLifespan() {
        return forgeweave$lifespan;
    }

    @Override
    public void forgeweave$setLifespan(int ticks) {
        forgeweave$lifespan = ticks;
    }

    /** Under NeoForge's name, which {@code DroppedItemLifeGameTests} read off a saved drop there. */
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void forgeweave$saveLifespan(ValueOutput output, CallbackInfo info) {
        if (forgeweave$lifespan != VANILLA) {
            output.putInt("Lifespan", forgeweave$lifespan);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void forgeweave$loadLifespan(ValueInput input, CallbackInfo info) {
        forgeweave$lifespan = input.getIntOr("Lifespan", forgeweave$lifespan);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "CONSTANT", args = "intValue=6000"))
    private int forgeweave$lifespan(int vanilla) {
        // Another mod's number wins until this item was given a life of its own.
        return forgeweave$lifespan == VANILLA ? vanilla : forgeweave$lifespan;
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
