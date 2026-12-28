package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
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

    @WrapOperation(method = "getBlockBounciness", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;getBounceRestitution()F"))
    private float forgeweave$bounce(Block block, Operation<Float> original) {
        Entity self = (Entity) (Object) this;
        BlockPos pos = self.getBlockPosBelowThatAffectsMyMovement();
        BlockState state = self.level().getBlockState(pos);
        float vanilla = original.call(block);
        // A block that does not answer for itself gives back vanilla's number, so another mod's change to it stays.
        float own = state.is(block) ? block.getBounceRestitution(self.level(), pos, state, self) : vanilla;
        return own == block.getBounceRestitution() ? vanilla : own;
    }
}
