package dev.gkissel.forgeweave.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.PiercingWeapon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** A spear that {@link ReplacedGear} blocks does not stab. {@code MinecraftMixin} makes the click a plain hit. */
@Mixin(PiercingWeapon.class)
abstract class PiercingWeaponMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void forgeweave$replacedSpearDoesNotStab(LivingEntity attacker, EquipmentSlot slot, CallbackInfo callback) {
        if (ReplacedGear.blocks(attacker, attacker.getItemBySlot(slot))) {
            callback.cancel();
        }
    }
}
