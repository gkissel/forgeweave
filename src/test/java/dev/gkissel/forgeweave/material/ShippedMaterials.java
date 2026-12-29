package dev.gkissel.forgeweave.material;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.TestRegistries;

/** Every material JSON the mod ships, in a registry the assembly code can look them up in. */
public final class ShippedMaterials {

    /**
     * The shipped registry, with the materials in {@code toolOnly} as an addon could write them: a tool
     * head and nothing for armor. No material of ours is like that since every tool head makes plating.
     */
    public static HolderLookup.Provider registries(String... toolOnly) throws IOException {
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("settings.gradle"))) {
            root = root.getParent();
        }
        RegistryAccess builtIn = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        RegistryOps<JsonElement> ops = TestRegistries.ops(JsonOps.INSTANCE, builtIn);
        MappedRegistry<Material> materials = new MappedRegistry<>(Material.REGISTRY, Lifecycle.stable());
        try (Stream<Path> files = Files.list(root.resolve("src/main/resources/data/forgeweave/forgeweave/material"))) {
            for (Path file : files.sorted().toList()) {
                Identifier id = Identifier.fromNamespaceAndPath("forgeweave",
                        file.getFileName().toString().replace(".json", ""));
                JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                materials.register(ResourceKey.create(Material.REGISTRY, id),
                        Material.CODEC.parse(ops, Set.of(toolOnly).contains(id.getPath()) ? withoutArmor(json) : json).getOrThrow(),
                        RegistrationInfo.BUILT_IN);
            }
        }
        materials.freeze();
        // 26.1: building a tool looks its tier tag and its mineable tags up in the block registry, and
        // no datapack is loaded here. Bind every block tag the mod has data for, empty.
        HolderLookup<Block> blocks = TestRegistries.lenient(builtIn).lookupOrThrow(Registries.BLOCK);
        FileToIdConverter blockTags = FileToIdConverter.json(Registries.tagsDirPath(Registries.BLOCK));
        blockTags.listMatchingResources(TestRegistries.serverData()).keySet()
                .forEach(file -> blocks.get(TagKey.create(Registries.BLOCK, blockTags.fileToId(file))));
        return new RegistryAccess.ImmutableRegistryAccess(List.of(materials)).freeze();
    }

    /** {@code material} without its plating, its maille and its traits for armor. */
    public static JsonObject withoutArmor(JsonObject material) {
        JsonObject json = material.deepCopy();
        json.remove("plating");
        json.remove("maille");
        json.getAsJsonObject("traits").remove("armor");
        return json;
    }

    private ShippedMaterials() {}
}
