package dev.gkissel.forgeweave.fabric.data.mixin;

import java.util.Collection;
import java.util.Map;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagLoader;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.data.PendingItemTags;

/** Hands the item tags to {@link PendingItemTags} when the game has read them. */
@Mixin(TagLoader.class)
abstract class TagLoaderMixin<T> {
    @Shadow
    @Final
    private String directory;

    @Inject(method = "loadAndBuild", at = @At("RETURN"))
    private void forgeweave$noteItemTags(CallbackInfoReturnable<Map<ResourceLocation, Collection<T>>> info) {
        if (directory.equals(Registries.tagsDirPath(Registries.ITEM))) {
            PendingItemTags.prepared(info.getReturnValue());
        }
    }
}
