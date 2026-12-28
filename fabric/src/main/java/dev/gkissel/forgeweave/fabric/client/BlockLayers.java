package dev.gkissel.forgeweave.fabric.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Which of our blocks are drawn with see-through pixels. NeoForge reads that from {@code render_type} in the model
 * files; the build collects it from there into one file for the game's own list ({@code FabricResources}).
 */
public final class BlockLayers {
    private static final String FILE = "/assets/forgeweave/fabric_block_layers.json";

    public static void register() {
        try (InputStream in = BlockLayers.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException("The jar has no " + FILE);
            }
            JsonObject layers = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String name : layers.keySet()) {
                RenderType type = type(name);
                layers.getAsJsonArray(name).forEach(block -> BlockRenderLayerMap.INSTANCE.putBlock(
                        BuiltInRegistries.BLOCK.get(ResourceLocation.parse(block.getAsString())), type));
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("Cannot read " + FILE, unreadable);
        }
    }

    private static RenderType type(String name) {
        return switch (name) {
            case "minecraft:cutout" -> RenderType.cutout();
            case "minecraft:cutout_mipped" -> RenderType.cutoutMipped();
            case "minecraft:translucent" -> RenderType.translucent();
            default -> throw new IllegalArgumentException("Unknown render type " + name);
        };
    }

    private BlockLayers() {}
}
