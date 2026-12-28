package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.function.Function;

import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.client.model.FileContext;

/**
 * The game builds every model below {@code item/generated} anew from its layers and drops the rest of the file.
 * One that names a loader of ours stays as it is, and {@code BlockModelMixin} bakes it.
 */
@Mixin(ItemModelGenerator.class)
abstract class ItemModelGeneratorMixin {
    @Inject(method = "generateBlockModel", at = @At("HEAD"), cancellable = true)
    private void forgeweave$keep(Function<Material, TextureAtlasSprite> sprites, BlockModel model, CallbackInfoReturnable<BlockModel> info) {
        if (new FileContext(model).geometry() != null) {
            info.setReturnValue(model);
        }
    }
}
