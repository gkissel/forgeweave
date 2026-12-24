package dev.gkissel.forgeweave.material;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Every material JSON the mod ships, in a registry the assembly code can look them up in. */
public final class ShippedMaterials {

    public static HolderLookup.Provider registries() throws IOException {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("settings.gradle"))) {
            root = root.getParent();
        }
        RegistryOps<JsonElement> ops =
                RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        MappedRegistry<Material> materials = new MappedRegistry<>(Material.REGISTRY, Lifecycle.stable());
        try (Stream<Path> files = Files.list(root.resolve("src/main/resources/data/forgeweave/forgeweave/material"))) {
            for (Path file : files.sorted().toList()) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("forgeweave",
                        file.getFileName().toString().replace(".json", ""));
                materials.register(ResourceKey.create(Material.REGISTRY, id),
                        Material.CODEC.parse(ops, JsonParser.parseString(Files.readString(file))).getOrThrow(),
                        RegistrationInfo.BUILT_IN);
            }
        }
        materials.freeze();
        return new RegistryAccess.ImmutableRegistryAccess(List.of(materials)).freeze();
    }

    private ShippedMaterials() {}
}
