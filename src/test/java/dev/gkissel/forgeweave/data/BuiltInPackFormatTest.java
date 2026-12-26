package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.PackCompatibility;

/**
 * The built-in packs have to declare the pack format of the Minecraft version this branch is for, or the
 * pack screens mark them as made for an older version. Fails after a Minecraft update until they do.
 */
class BuiltInPackFormatTest {

    @ParameterizedTest
    @CsvSource({
            "resourcepacks/legacy, CLIENT_RESOURCES",
            "datapacks/apotheosis, SERVER_DATA",
            "datapacks/mekanism, SERVER_DATA",
            "datapacks/powah, SERVER_DATA"})
    void thePackIsCompatibleWithThisMinecraftVersion(String pack, PackType type) throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Path root = Path.of("").toAbsolutePath();
        while (!Files.exists(root.resolve("settings.gradle"))) {
            root = root.getParent();
        }
        String json = Files.readString(root.resolve("src/main/resources").resolve(pack).resolve("pack.mcmeta"));
        PackMetadataSection meta = PackMetadataSection.forPackType(type).codec()
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json).getAsJsonObject().get("pack")).getOrThrow();
        assertEquals(PackCompatibility.COMPATIBLE, PackCompatibility.forVersion(meta.supportedFormats(),
                SharedConstants.getCurrentVersion().packVersion(type)));
    }
}
