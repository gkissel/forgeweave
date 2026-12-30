package dev.gkissel.forgeweave.fabric.gametest.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.extract.LevelExtractor;

/**
 * Draws the client's own player also when somebody else's eyes are the camera, as NeoForge does. The game leaves
 * it out then, and the harness films worn armor through an armor stand.
 */
@Mixin(LevelExtractor.class)
abstract class OwnPlayerMixin {
    @WrapOperation(method = "extractVisibleEntities", constant = @Constant(classValue = LocalPlayer.class))
    private boolean forgeweave$drawn(Object entity, Operation<Boolean> isOwnPlayer) {
        return false;
    }
}
