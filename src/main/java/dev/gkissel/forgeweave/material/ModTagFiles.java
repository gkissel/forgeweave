package dev.gkissel.forgeweave.material;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;

import org.slf4j.Logger;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagFile;

import net.neoforged.fml.ModList;
import net.neoforged.fml.jarcontents.JarResource;
import net.neoforged.neoforgespi.language.IModFileInfo;

/**
 * The item tag files the installed mods ship, for {@link CommonTagCondition}. The Fabric module has a
 * class of the same name that asks Fabric's loader instead.
 */
final class ModTagFiles {
    private static final Logger LOGGER = LogUtils.getLogger();

    private ModTagFiles() {}

    static List<TagFile> read(Identifier tag) {
        List<TagFile> files = new ArrayList<>();
        for (IModFileInfo mod : ModList.get().getModFiles()) {
            JarResource resource = mod.getFile().getContents()
                    .get("data/" + tag.getNamespace() + "/tags/item/" + tag.getPath() + ".json");
            if (resource == null) {
                continue;
            }
            try (Reader reader = resource.bufferedReader()) {
                files.add(TagFile.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                        .getOrThrow(JsonParseException::new));
            } catch (IOException | JsonParseException failure) {
                // Not Forgeweave's file: vanilla's own tag loader reports it as an error later.
                LOGGER.debug("Skipping unreadable tag {} in {}", tag, mod.getFile().getFileName(), failure);
            }
        }
        return files;
    }
}
