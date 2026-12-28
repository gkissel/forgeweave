package dev.gkissel.forgeweave.fabric.registry;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;

import dev.gkissel.forgeweave.fabric.attachment.AttachmentType;
import dev.gkissel.forgeweave.fabric.data.ICondition;
import dev.gkissel.forgeweave.fabric.fluid.FluidType;
import dev.gkissel.forgeweave.fabric.recipe.IngredientType;

/** Names for the things NeoForge keeps in registries and Fabric keeps elsewhere. {@link Registrations} has a sink for each. */
public final class NeoForgeRegistries {
    /** The registry keys. */
    public static final class Keys {
        public static final ResourceKey<Registry<AttachmentType<?>>> ATTACHMENT_TYPES = key("attachment_types");
        public static final ResourceKey<Registry<MapCodec<? extends ICondition>>> CONDITION_CODECS = key("condition_codecs");
        public static final ResourceKey<Registry<IngredientType<?>>> INGREDIENT_TYPES = key("ingredient_types");

        public static final ResourceKey<Registry<FluidType>> FLUID_TYPES = key("fluid_type");

        private static <T> ResourceKey<Registry<T>> key(String name) {
            return ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("forgeweave", name));
        }

        private Keys() {}
    }

    private NeoForgeRegistries() {}
}
