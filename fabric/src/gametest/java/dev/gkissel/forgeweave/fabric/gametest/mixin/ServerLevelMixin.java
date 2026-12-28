package dev.gkissel.forgeweave.fabric.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.fabric.gametest.support.EntityJoinLevelEvent;
import dev.gkissel.forgeweave.fabric.gametest.support.PlayLevelSoundEvent;

/** Lets the tests see what a level is told to add and to play. */
// Before the mod's own mixin, which stops an item from joining to put another entity in its place.
@Mixin(value = ServerLevel.class, priority = 500)
abstract class ServerLevelMixin {
    @Inject(method = "addEntity", at = @At("HEAD"))
    private void forgeweave$join(Entity entity, CallbackInfoReturnable<Boolean> info) {
        EventBus.INSTANCE.post(new EntityJoinLevelEvent(entity, (ServerLevel) (Object) this));
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"))
    private void forgeweave$sound(Player except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source,
            float volume, float pitch, long seed, CallbackInfo info) {
        EventBus.INSTANCE.post(new PlayLevelSoundEvent.AtPosition((ServerLevel) (Object) this, new Vec3(x, y, z), sound, volume, pitch));
    }
}
