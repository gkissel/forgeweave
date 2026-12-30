package dev.gkissel.forgeweave.fabric.platform.mixin;

import java.util.Optional;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.Forgeweave;

/** Fabric's aliases answer every question a registry takes but this one, which reads the blocks of saved structures. */
@Mixin(MappedRegistry.class)
abstract class MappedRegistryMixin<T> {
    @Shadow
    public abstract Optional<Holder.Reference<T>> getHolder(ResourceLocation id);

    @ModifyReturnValue(method = "getHolder(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;", at = @At("RETURN"))
    private Optional<Holder.Reference<T>> forgeweave$alias(Optional<Holder.Reference<T>> found, ResourceKey<T> key) {
        return found.isEmpty() && key != null && key.location().getNamespace().equals(Forgeweave.MODID) ? getHolder(key.location()) : found;
    }
}
