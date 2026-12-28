package dev.gkissel.forgeweave.fabric.data.mixin;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.data.PendingItemTags;

/** Hands the item tags to {@link PendingItemTags} when the game has read them. */
@Mixin(MappedRegistry.class)
abstract class MappedRegistryMixin<T> {
    @Inject(method = "prepareTagReload", at = @At("RETURN"))
    private void forgeweave$noteItemTags(TagLoader.LoadResult<T> tags, CallbackInfoReturnable<Registry.PendingTags<T>> info) {
        if (tags.key().equals(Registries.ITEM)) {
            PendingItemTags.prepared(tags.tags());
        }
    }
}
