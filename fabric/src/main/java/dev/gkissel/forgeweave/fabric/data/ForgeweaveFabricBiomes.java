package dev.gkissel.forgeweave.fabric.data;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.GenerationStep;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Our ores in the biomes. Fabric API for this version takes them from code, so this reads the files NeoForge
 * reads, in the form {@code FabricResources} gives them, once from the jar. A datapack cannot change them.
 */
public final class ForgeweaveFabricBiomes {
    static final String FOLDER = "data/forgeweave/fabric/biome_modifier";

    /** Called once at startup. */
    public static void register() {
        Path folder = FabricLoader.getInstance().getModContainer(Forgeweave.MODID).orElseThrow().findPath(FOLDER).orElseThrow();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.sorted().toList()) {
                try (Reader reader = Files.newBufferedReader(file)) {
                    add(JsonParser.parseReader(reader).getAsJsonObject());
                }
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("Cannot read " + folder, unreadable);
        }
    }

    private static void add(JsonObject modifier) {
        // Asked when a world first loads: Fabric API may not know its own conditions yet as mods start.
        Supplier<Boolean> wanted = Suppliers.memoize(() -> !modifier.has("fabric:load_conditions") || ResourceCondition.CONDITION_CODEC
                .parse(JsonOps.INSTANCE, modifier.get("fabric:load_conditions")).getOrThrow().test((RegistryOps.RegistryInfoLookup) null));
        Predicate<BiomeSelectionContext> named = biomes(modifier.get("biomes"));
        Predicate<BiomeSelectionContext> biomes = context -> wanted.get() && named.test(context);
        GenerationStep.Decoration step = GenerationStep.Decoration.CODEC.parse(JsonOps.INSTANCE, modifier.get("step")).getOrThrow();
        for (JsonElement feature : modifier.getAsJsonArray("features")) {
            BiomeModifications.addFeature(biomes, step,
                    ResourceKey.create(Registries.PLACED_FEATURE, Identifier.parse(feature.getAsString())));
        }
    }

    /** One tag, or a list of biomes. */
    private static Predicate<BiomeSelectionContext> biomes(JsonElement biomes) {
        if (biomes.isJsonPrimitive() && biomes.getAsString().startsWith("#")) {
            return BiomeSelectors.tag(TagKey.create(Registries.BIOME, Identifier.parse(biomes.getAsString().substring(1))));
        }
        List<Identifier> names = (biomes.isJsonArray() ? biomes.getAsJsonArray().asList() : List.of(biomes)).stream()
                .map(name -> Identifier.parse(name.getAsString())).toList();
        return context -> names.contains(context.getBiomeKey().identifier());
    }

    private ForgeweaveFabricBiomes() {}
}
