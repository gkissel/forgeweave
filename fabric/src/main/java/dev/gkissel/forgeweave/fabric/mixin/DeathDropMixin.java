package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.GameHooks;

/** What an inventory and worn equipment spill when their owner dies. {@code EntityMixin} has the loot. */
@Mixin({Inventory.class, EntityEquipment.class})
abstract class DeathDropMixin {

    @WrapOperation(method = "dropAll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean forgeweave$holdDrop(Level level, Entity dropped, Operation<Boolean> original) {
        return dropped instanceof ItemEntity item && GameHooks.holdDeathDrop(item) || original.call(level, dropped);
    }
}
