package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.TeleportHolder;

@Mixin(TeleportRandomlyConsumeEffect.class)
abstract class TeleportRandomlyConsumeEffectMixin {

    @WrapMethod(method = "apply")
    private boolean forgeweave$teleport(Level level, ItemStack stack, LivingEntity user, Operation<Boolean> original) {
        TeleportHolder self = (TeleportHolder) user;
        self.forgeweave$teleport(EntityTeleportEvent.ItemConsumption::new);
        try {
            return original.call(level, stack, user);
        } finally {
            self.forgeweave$teleport(null);
        }
    }
}
