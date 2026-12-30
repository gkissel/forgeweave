package dev.gkissel.forgeweave.material;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;

import org.slf4j.Logger;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagFile;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/** The root project's class of the same name, asking Fabric's loader for the installed mods. */
final class ModTagFiles {
    private static final Logger LOGGER = LogUtils.getLogger();

    private ModTagFiles() {}

    static List<TagFile> read(ResourceLocation tag) {
        List<TagFile> files = new ArrayList<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            Optional<Path> file = mod.findPath("data/" + tag.getNamespace() + "/tags/item/" + tag.getPath() + ".json");
            if (file.isEmpty()) {
                continue;
            }
            try (Reader reader = Files.newBufferedReader(file.get())) {
                files.add(TagFile.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                        .getOrThrow(JsonParseException::new));
            } catch (IOException | JsonParseException failure) {
                // Not Forgeweave's file: vanilla's own tag loader reports it as an error later.
                LOGGER.debug("Skipping unreadable tag {} in {}", tag, mod.getMetadata().getId(), failure);
            }
        }
        return files;
    }
}
