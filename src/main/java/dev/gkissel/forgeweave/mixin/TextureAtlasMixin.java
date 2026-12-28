package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.client.tierspread.IdleBricks;

/**
 * Lets the atlas skip the animations of our own idle strips while no block in view has them. NeoForge has no
 * event for that.
 *
 * <p>The atlas makes, draws and closes them like all others, and every other sprite is left alone. So mods that
 * switch animations off, such as Sodium Extra, work on both.
 */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
    @WrapOperation(method = "upload", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;createAnimationState(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;I)Lnet/minecraft/client/renderer/texture/SpriteContents$AnimationState;"))
    private SpriteContents.AnimationState forgeweave$knowIdleStrips(TextureAtlasSprite sprite, GpuBufferSlice ubo, int size,
            Operation<SpriteContents.AnimationState> original) {
        SpriteContents.AnimationState state = original.call(sprite, ubo, size);
        IdleBricks.animates(sprite, state);
        return state;
    }

    @WrapWithCondition(method = "cycleAnimationFrames", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/SpriteContents$AnimationState;tick()V"))
    private boolean forgeweave$skipIdleStrips(SpriteContents.AnimationState state) {
        return !IdleBricks.rests(state);
    }

    @WrapOperation(method = "uploadAnimationFrames", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/SpriteContents$AnimationState;needsToDraw()Z"))
    private boolean forgeweave$leaveIdleStrips(SpriteContents.AnimationState state, Operation<Boolean> original) {
        return !IdleBricks.rests(state) && original.call(state);
    }
}
