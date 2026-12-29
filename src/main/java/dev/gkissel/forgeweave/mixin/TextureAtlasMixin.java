package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.client.tierspread.IdleBricks;

/**
 * Hands the animations of our own idle strips to {@link IdleBricks}, which updates them only while they are in
 * view. NeoForge has no event that tells whose a ticker is.
 *
 * <p>Every other sprite keeps what it got. Mods that switch animations off, such as Sodium Extra, wrap the same
 * call and answer null, for our strips as well: those then stay still. The priority puts this around theirs, so
 * that it sees their answer. The other way round it would take the animation before they are asked.
 */
@Mixin(value = TextureAtlas.class, priority = 2000)
abstract class TextureAtlasMixin {
    @WrapOperation(method = "upload", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;createTicker()Lnet/minecraft/client/renderer/texture/TextureAtlasSprite$Ticker;"))
    private TextureAtlasSprite.Ticker forgeweave$takeIdleStrips(TextureAtlasSprite sprite, Operation<TextureAtlasSprite.Ticker> original) {
        TextureAtlasSprite.Ticker ticker = original.call(sprite);
        return IdleBricks.isStrip(sprite.contents().name()) ? IdleBricks.take(sprite, ticker) : ticker;
    }
}
