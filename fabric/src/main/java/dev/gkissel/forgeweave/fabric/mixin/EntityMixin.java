package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.event.EntityEvent;
import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.NeoForge;

/** The end of an entity's constructor, what it drops when it dies, and what it bounces off. */
@Mixin(Entity.class)
abstract class EntityMixin {

    @Inject(method = "<init>", at = @At("TAIL"))
    private void forgeweave$constructed(EntityType<?> type, Level level, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new EntityEvent.EntityConstructing((Entity) (Object) this));
    }

    @WrapOperation(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean forgeweave$holdDrop(ServerLevel level, Entity dropped, Operation<Boolean> original) {
        return dropped instanceof ItemEntity item && GameHooks.holdEntityDrop((Entity) (Object) this, item) || original.call(level, dropped);
    }

    @WrapOperation(method = "restituteMovementAfterCollisions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getBlockBounciness(Lnet/minecraft/world/level/block/Block;)D"))
    private double forgeweave$bounce(Entity self, Block block, Operation<Double> original, @Local(argsOnly = true) BlockState state) {
        float own = block.getBounceRestitution(self.level(), self.getOnPosLegacy(), state, self);
        if (own == block.getBounceRestitution()) {
            return original.call(self, block); // the block has no answer of its own
        }
        return self instanceof LivingEntity ? own : own * 0.8F; // vanilla's share for everything not alive
    }
}
