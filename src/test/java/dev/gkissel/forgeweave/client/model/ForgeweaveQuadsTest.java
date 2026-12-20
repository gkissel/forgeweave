package dev.gkissel.forgeweave.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Holds {@link ForgeweaveQuads#retexture} to the atlas of the sprite it swaps in. Vanilla keeps {@code
 * textures/item/} on one atlas and everything the material finishes use on another, and a quad that names
 * the wrong one draws a plain square or nothing, with no error in the log.
 */
class ForgeweaveQuadsTest {
    private static final String ASSETS = "resources/assets/forgeweave/";
    private static final int CLEAR = 0;
    private static final int SOLID = 0xFFFFFFFF;
    private static final int GLASSY = 0x80FFFFFF;

    private static final class Sprite extends TextureAtlasSprite {
        Sprite(Identifier atlas, String name, int x, int y, int corner) {
            super(atlas, contents(name, corner), 256, 256, x, y, 0);
        }

        /** Solid 16x16 art with one {@code corner} pixel, which is what decides its transparency. */
        private static SpriteContents contents(String name, int corner) {
            NativeImage image = new NativeImage(16, 16, false);
            image.fillRect(0, 0, 16, 16, SOLID);
            image.setPixel(0, 0, corner);
            return new SpriteContents(Identifier.fromNamespaceAndPath(Forgeweave.MODID, name), new FrameSize(16, 16), image);
        }
    }

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Every base texture a shipped part or tool draws, finished the way the game finishes it. */
    @Test
    void everyPartAndToolLayerDrawsItsFinishFromTheBlockAtlas() throws IOException {
        Map<String, String> layers = partAndToolLayers();
        assertFalse(layers.isEmpty(), "found no part or tool models to check");
        assertTrue(layers.keySet().stream().anyMatch(texture -> texture.startsWith("item/")),
                "no part or tool has its base texture under item/ any more, so this checks less than it says");

        TextureAtlasSprite finish = new Sprite(TextureAtlas.LOCATION_BLOCKS, "material_finishes/test", 64, 128, CLEAR);
        List<String> wrong = new ArrayList<>();
        layers.forEach((texture, model) -> {
            Identifier atlas = texture.startsWith("item/") ? TextureAtlas.LOCATION_ITEMS : TextureAtlas.LOCATION_BLOCKS;
            if (!drawsFrom(new Sprite(atlas, texture, 32, 16, CLEAR), finish, Sheets.cutoutBlockItemSheet())) {
                wrong.add(model + " (" + texture + ")");
            }
        });
        assertEquals(List.of(), wrong, "these draw their material finish from the wrong atlas");
    }

    @Test
    void atlasAndTransparencyFollowTheNewSprite() {
        TextureAtlasSprite item = new Sprite(TextureAtlas.LOCATION_ITEMS, "item/test", 32, 16, CLEAR);
        TextureAtlasSprite block = new Sprite(TextureAtlas.LOCATION_BLOCKS, "block/test", 64, 128, CLEAR);
        TextureAtlasSprite glassy = new Sprite(TextureAtlas.LOCATION_BLOCKS, "block/glassy", 64, 128, GLASSY);

        assertTrue(drawsFrom(block, item, Sheets.cutoutItemSheet()), "block atlas to item atlas");
        assertTrue(drawsFrom(block, block, Sheets.cutoutBlockItemSheet()), "block atlas to itself");
        assertTrue(drawsFrom(item, glassy, Sheets.translucentBlockItemSheet()), "a see-through sprite");
        BakedQuad quad = ForgeweaveQuads.retexture(quads(item).getFirst(), glassy, -1);
        assertSame(ChunkSectionLayer.TRANSLUCENT, quad.materialInfo().layer(), "the layer it draws on in the world");
    }

    /** Whether all of {@code source}'s geometry, swapped to {@code target}, samples {@code target} through {@code sheet}. */
    private static boolean drawsFrom(TextureAtlasSprite source, TextureAtlasSprite target, RenderType sheet) {
        return quads(source).stream().map(quad -> ForgeweaveQuads.retexture(quad, target, -1))
                .allMatch(quad -> quad.materialInfo().sprite() == target && quad.materialInfo().itemRenderType() == sheet);
    }

    private static List<BakedQuad> quads(TextureAtlasSprite sprite) {
        return ForgeweaveQuads.extrude(sprite, 0, BlockModelRotation.IDENTITY);
    }

    /** Base texture to the first model using it, for every model a {@code forgeweave:part} or {@code forgeweave:tool} names. */
    private static Map<String, String> partAndToolLayers() throws IOException {
        Map<String, String> layers = new TreeMap<>();
        for (String root : List.of("src/main/", "src/generated/")) {
            Path items = projectRoot().resolve(root + ASSETS + "items");
            if (!Files.isDirectory(items)) {
                continue;
            }
            try (Stream<Path> files = Files.list(items)) {
                for (Path file : files.toList()) {
                    collect(read(file), layers);
                }
            }
        }
        return layers;
    }

    private static void collect(JsonElement element, Map<String, String> layers) throws IOException {
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                collect(child, layers);
            }
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("type") && List.of("forgeweave:part", "forgeweave:tool").contains(object.get("type").getAsString())) {
            String model = Identifier.parse(object.get("model").getAsString()).getPath();
            for (Map.Entry<String, JsonElement> texture : model(model).getAsJsonObject("textures").entrySet()) {
                layers.putIfAbsent(Identifier.parse(texture.getValue().getAsString()).getPath(), model);
            }
        }
        for (Map.Entry<String, JsonElement> child : object.entrySet()) {
            if (!child.getValue().isJsonPrimitive()) {
                collect(child.getValue(), layers);
            }
        }
    }

    private static JsonObject model(String path) throws IOException {
        Path generated = projectRoot().resolve("src/generated/" + ASSETS + "models/" + path + ".json");
        return read(Files.exists(generated) ? generated
                : projectRoot().resolve("src/main/" + ASSETS + "models/" + path + ".json")).getAsJsonObject();
    }

    private static JsonElement read(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file)) {
            return JsonParser.parseReader(reader);
        }
    }

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }
}
