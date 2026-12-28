package dev.gkissel.forgeweave.fabric.data.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagLoader;

import dev.gkissel.forgeweave.fabric.data.PendingItemTags;

/** Tells {@link PendingItemTags} what the reload under way found in the item tags. */
@Mixin(MappedRegistry.class)
abstract class MappedRegistryMixin<T> {
    @Shadow
    public abstract ResourceKey<? extends Registry<T>> key();

    @Inject(method = "prepareTagReload", at = @At("HEAD"))
    private void forgeweave$rememberItemTags(TagLoader.LoadResult<T> tags,
            CallbackInfoReturnable<Registry.PendingTags<T>> pending) {
        if (key().equals(Registries.ITEM)) {
            PendingItemTags.remember(tags);
        }
    }
}
