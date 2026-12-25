package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.tool.ToolArt;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The heavy set has its own art: icons and worn sheets that differ from the plate set's, are all on
 * disk at the right size, and cover the boxes {@link HeavyArmorModel} adds to the vanilla mesh.
 */
class HeavyArmorArtTest {
    private static final Path RESOURCES = projectRoot().resolve("src/main/resources");
    private static final Path TEXTURES = RESOURCES.resolve("assets/forgeweave/textures");
    private static final Path MODELS = projectRoot().resolve("src/generated/resources/assets/forgeweave/models/item");

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Path projectRoot() {
        for (Path candidate = Path.of("").toAbsolutePath(); candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found)");
    }

    private static BufferedImage read(Path png, int width, int height) throws IOException {
        assertTrue(Files.isRegularFile(png), png + " is missing -- run scripts/generate_heavy_armor_art.py");
        BufferedImage image = ImageIO.read(png.toFile());
        assertEquals(width, image.getWidth(), png.toString());
        assertEquals(height, image.getHeight(), png.toString());
        return image;
    }

    private static List<String> modelTextures(String model) throws IOException {
        JsonObject textures = JsonParser.parseString(Files.readString(MODELS.resolve(model + ".json")))
                .getAsJsonObject().getAsJsonObject("textures");
        List<String> layers = new ArrayList<>();
        for (int layer = 0; textures.has("layer" + layer); layer++) {
            layers.add(textures.get("layer" + layer).getAsString().replace("forgeweave:", ""));
        }
        return layers;
    }

    @Test
    void heavyIconsAreTheirOwnThreeLayers() throws IOException {
        for (ToolConstants.Entry piece : ToolConstants.HEAVY_ARMOR) {
            String id = piece.id();
            String light = id.substring(ToolConstants.HEAVY_PREFIX.length());
            assertEquals(List.of("tools/" + id + "_maille", "tools/" + id + "_plating", "tools/" + id + "_plate"),
                    modelTextures(id));
            assertEquals(List.of("tools/" + id + "_maille", "tools/" + id + "_plating_broken", "tools/" + id + "_plate"),
                    modelTextures(id + "_broken"));
            for (String texture : modelTextures(id)) {
                read(TEXTURES.resolve(texture + ".png"), 16, 16);
            }
            BufferedImage plating = read(TEXTURES.resolve("tools/" + id + "_plating.png"), 16, 16);
            BufferedImage broken = read(TEXTURES.resolve("tools/" + id + "_plating_broken.png"), 16, 16);
            BufferedImage lightPlating = read(TEXTURES.resolve("derived/tools/" + light + "_plating.png"), 16, 16);
            assertFalse(samePixels(plating, broken), id + ": the broken plating must look broken");
            assertFalse(samePixels(plating, lightPlating), id + ": must not reuse the plate set's sprite");
        }
    }

    /** {@code toolMaterialTint} reads the slot from here: maille, plating, then the large plate. */
    @Test
    void eachHeavyLayerTintsFromItsOwnPart() {
        assertEquals(List.of(1, 0, 2), ToolArt.layerSlots(ToolConstants.HEAVY_CHESTPLATE.parts()));
        assertEquals(List.of("maille", "plating", "plate"), ToolArt.layers(ToolConstants.HEAVY_CHESTPLATE.parts()));

        List<ResourceLocation> parts = Stream.of("iron", "cobalt", "obsidian")
                .map(name -> ResourceLocation.fromNamespaceAndPath("forgeweave", name)).toList();
        ItemStack heavy = new ItemStack(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE.get());
        heavy.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(),
                ToolMaterials.of(ToolConstants.HEAVY_CHESTPLATE.parts(), parts));
        assertEquals(parts.get(1), ArmorPieceItem.layerMaterial(heavy, 0));
        assertEquals(parts.get(0), ArmorPieceItem.layerMaterial(heavy, 1));
        assertEquals(parts.get(2), ArmorPieceItem.layerMaterial(heavy, 2));
    }

    @Test
    void wornSheetsAreTheSetsOwn() throws IOException {
        assertEquals(ForgeweaveItems.HEAVY_ARMOR_MATERIAL, ForgeweaveItems.ARMOR_HEAVY_HELMET.get().getMaterial());
        assertEquals(ForgeweaveItems.PLATE_ARMOR_MATERIAL, ForgeweaveItems.ARMOR_HELMET.get().getMaterial());
        List<ArmorMaterial.Layer> light = new ArrayList<>(ArmorPieceItem.plateMaterial().layers());
        List<ArmorMaterial.Layer> heavy = new ArrayList<>(ArmorPieceItem.heavyMaterial().layers());
        assertEquals(4, heavy.size(), "maille, plating, large plate, modifier marks");
        assertEquals(light.removeLast(), heavy.removeLast(), "both sets draw the marks the same way, last");
        for (boolean inner : new boolean[] {false, true}) {
            for (int layer = 0; layer < heavy.size(); layer++) {
                ResourceLocation texture = heavy.get(layer).texture(inner);
                BufferedImage sheet = read(RESOURCES.resolve("assets/forgeweave/" + texture.getPath()), 64, 32);
                if (layer < light.size()) {
                    ResourceLocation plate = light.get(layer).texture(inner);
                    assertNotEquals(plate, texture);
                    assertFalse(samePixels(sheet, read(RESOURCES.resolve("assets/forgeweave/" + plate.getPath()), 64, 32)));
                }
            }
        }
    }

    /** The heavy set is Forgeweave's own design, so the Legacy pack never overrides it. */
    @Test
    void legacyPackShipsNoHeavyArt() throws IOException {
        try (Stream<Path> files = Files.walk(RESOURCES.resolve("resourcepacks/legacy"))) {
            assertEquals(List.of(), files.filter(file -> file.getFileName().toString().startsWith("heavy_")).toList());
        }
    }

    /**
     * Every added box must land on painted pixels, or it would draw as a hole. The face that lies
     * against the armor is not painted, so this looks at the front and outer faces only.
     */
    @Test
    void addedBoxesAreFullyPainted() throws IOException {
        assertEquals(14, checkBoxes(HeavyArmorModel.outerLayer(), false));
        assertEquals(4, checkBoxes(HeavyArmorModel.leggingsLayer(), true));
    }

    /** Two added plates on one limb must not share a front plane, or they z-fight (heavy knee over heavy cuff). */
    @Test
    void addedBoxesOnALimbNeverShareAFrontPlane() {
        Map<String, String> planes = new HashMap<>();
        for (LayerDefinition layer : List.of(HeavyArmorModel.outerLayer(), HeavyArmorModel.leggingsLayer())) {
            layer.bakeRoot().visit(new PoseStack(), (pose, path, index, cube) -> {
                if (path.contains("heavy_")) {
                    UvRecorder recorder = new UvRecorder();
                    cube.compile(pose, recorder, 0, 0, -1);
                    String limb = path.substring(0, path.indexOf("/heavy_"));
                    String clash = planes.put(limb + "@" + Math.round(recorder.minZ * 16 * 20), path + "#" + index);
                    assertNull(clash, path + "#" + index + " shares a front plane with " + clash);
                }
            });
        }
        assertEquals(18, planes.size());
    }

    /** Counts the added boxes after checking each one's front face against the composed sheet. */
    private static int checkBoxes(LayerDefinition layer, boolean inner) throws IOException {
        List<BufferedImage> sheets = new ArrayList<>();
        for (ArmorMaterial.Layer material : ArmorPieceItem.heavyMaterial().layers()) {
            sheets.add(read(RESOURCES.resolve("assets/forgeweave/" + material.texture(inner).getPath()), 64, 32));
        }
        List<String> boxes = new ArrayList<>();
        layer.bakeRoot().visit(new PoseStack(), (pose, path, index, cube) -> {
            if (path.contains("heavy_")) {
                boxes.add(path + "#" + index);
                checkFrontFace(pose, cube, sheets, path + "#" + index);
            }
        });
        return boxes.size();
    }

    private static void checkFrontFace(PoseStack.Pose pose, ModelPart.Cube cube, List<BufferedImage> sheets, String name) {
        UvRecorder recorder = new UvRecorder();
        cube.compile(pose, recorder, 0, 0, -1);
        assertTrue(recorder.frontFaces > 0, name);
        for (int y = Math.round(recorder.minV * 32); y < Math.round(recorder.maxV * 32); y++) {
            for (int x = Math.round(recorder.minU * 64); x < Math.round(recorder.maxU * 64); x++) {
                int px = x;
                int py = y;
                assertTrue(sheets.stream().anyMatch(sheet -> (sheet.getRGB(px, py) >>> 24) != 0),
                        name + " samples an empty pixel at " + x + "," + y);
            }
        }
    }

    private static boolean samePixels(BufferedImage a, BufferedImage b) {
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Collects the UV bounds of the faces that point forward (normal -z). */
    private static final class UvRecorder implements VertexConsumer {
        private float u;
        private float v;
        private float minU = 1;
        private float minV = 1;
        private float maxU;
        private float maxV;
        private int frontFaces;
        private float minZ = Float.MAX_VALUE;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            minZ = Math.min(minZ, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (z < -0.5F) {
                frontFaces++;
                minU = Math.min(minU, u);
                minV = Math.min(minV, v);
                maxU = Math.max(maxU, u);
                maxV = Math.max(maxV, v);
            }
            return this;
        }
    }
}
