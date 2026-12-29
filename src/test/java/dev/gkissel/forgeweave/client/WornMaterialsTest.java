package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;

import dev.gkissel.forgeweave.item.ArmorPieceItem;

/** The finish of worn armor: the tools' colors, on every material and every painted pixel, and never on a pack's own art. */
class WornMaterialsTest {
    private static final Path RESOURCES = projectRoot().resolve("src/main/resources");
    private static final Path TEXTURES = RESOURCES.resolve("assets/forgeweave/textures");
    private static final Path MATERIALS = RESOURCES.resolve("data/forgeweave/forgeweave/material");
    private static final Identifier PLATING = id("textures/entity/equipment/humanoid/derived/plating.png");
    private static final Identifier LEGGINGS = id("textures/entity/equipment/humanoid_leggings/derived/plating.png");

    private static final List<EquipmentClientInfo.LayerType> TYPES = List.of(EquipmentClientInfo.LayerType.HUMANOID,
            EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS);

    @TempDir
    Path packs;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void everyMaterialHasAFamily() throws IOException {
        WornMaterials.Index index = index();
        assertEquals(materials(), index.materials().keySet(), "run scripts/generate_worn_finishes.py");
        index.materials().forEach((material, family) ->
                assertTrue(index.families().containsKey(family), material + " is " + family));
    }

    /**
     * The darkest and the lightest a finish's tools get, as a share of their gray base. Flint has the
     * stone tools' two. An alloy's pattern says which metal a pixel is, and a metal has no pattern.
     */
    private static final Map<String, float[]> TOOL_STRENGTHS = Map.of(
            "wood", new float[] {0.74F, 1.23F}, "stone", new float[] {0.69F, 1.13F}, "flint", new float[] {0.69F, 1.13F},
            "organic", new float[] {0.70F, 1.18F}, "slime", new float[] {0.81F, 1.46F},
            "crystal", new float[] {0.80F, 1.34F}, "energy", new float[] {0.72F, 1.45F});

    /**
     * Holds {@link #TOOL_STRENGTHS} and {@link WornMaterials#paint} to the shipped tool sprites. Painted
     * at a finish's two strengths, a part's gray base has to give every pixel of the material's own
     * finished part, and both strengths have to turn up in it.
     */
    @Test
    void theTwoStrengthsPaintTheTools() throws IOException {
        WornMaterials.Index index = index();
        try (NativeImage base = read(TEXTURES.resolve("derived/item/large_plate.png"))) {
            for (String material : materials()) {
                List<NativeImage> painted = new ArrayList<>();
                for (int gray : toolGrays(index.materials().get(material))) {
                    painted.add(paintFlat(base, index, material, gray));
                }
                Set<Integer> used = new HashSet<>();
                try (NativeImage tool = read(TEXTURES.resolve("material_finishes/parts/" + material + "/large_plate.png"))) {
                    for (int y = 0; y < 16; y++) {
                        for (int x = 0; x < 16; x++) {
                            int expected = tool.getPixel(x, y);
                            boolean found = false;
                            for (int i = 0; i < painted.size(); i++) {
                                if (near(expected, painted.get(i).getPixel(x, y))) {
                                    found = true;
                                    if (expected >>> 24 != 0) {
                                        used.add(i);
                                    }
                                }
                            }
                            assertTrue(found, material + " at " + x + "," + y + ": the tool part has "
                                    + Integer.toHexString(expected));
                        }
                    }
                }
                assertEquals(painted.size(), used.size(), material + " does not use all of its tools' strengths");
                painted.forEach(NativeImage::close);
            }
        }
    }

    /**
     * The rule for a pattern: it may use any step between its tools' two strengths and none past them,
     * so worn armor is never darker or lighter than the same gray on a tool. It has to use at least
     * two, or it would be the flat color again.
     */
    @Test
    void patternsStayWithinTheStrengthsOfTheTools() throws IOException {
        for (Map.Entry<String, float[]> finish : TOOL_STRENGTHS.entrySet()) {
            int[] range = toolGrays(finish.getKey());
            for (Identifier sheet : List.of(PLATING, LEGGINGS)) {
                Set<Integer> grays = patternGrays(finish.getKey(), sheet);
                assertTrue(grays.size() >= 2, finish.getKey() + " on " + sheet + " is flat");
                for (int gray : grays) {
                    assertTrue(gray >= range[0] && gray <= range[1], finish.getKey() + " on " + sheet + " has " + gray
                            + ", and its tools stay in " + range[0] + " to " + range[1]);
                }
            }
        }
    }

    /** An alloy's pattern picks one of its two metals for each pixel, and shows both. */
    @Test
    void anAlloyShowsBothOfItsMetals() throws IOException {
        for (Identifier sheet : List.of(PLATING, LEGGINGS)) {
            assertEquals(Set.of(0, 255), patternGrays("alloy", sheet));
        }
    }

    /** Flint and stone looked alike in one flat gray. They share their colors, so their shapes have to differ. */
    @Test
    void flintHasAShapeOfItsOwn() throws IOException {
        assertEquals("flint", index().materials().get("flint"));
        assertEquals("stone", index().materials().get("stone"));
        for (Identifier sheet : List.of(PLATING, LEGGINGS)) {
            try (NativeImage flint = read(asset(WornMaterials.pattern("flint", sheet)));
                    NativeImage stone = read(asset(WornMaterials.pattern("stone", sheet)))) {
                assertFalse(Arrays.equals(flint.getPixels(), stone.getPixels()), sheet.toString());
            }
        }
    }

    /** Every pixel the armor paints has a value of the pattern, so no plate is left out of it. */
    @Test
    void patternsCoverEveryPaintedPixel() throws IOException {
        WornMaterials.Index index = index();
        for (Identifier layer : wornLayers()) {
            for (EquipmentClientInfo.LayerType type : TYPES) {
                Identifier sheet = sheet(layer, type);
                try (NativeImage base = read(asset(sheet))) {
                    for (String family : index.families().keySet()) {
                        if (index.families().get(family).shine() > 0) {
                            continue;
                        }
                        try (NativeImage pattern = read(asset(WornMaterials.pattern(family, sheet)))) {
                            assertEquals(64, pattern.getWidth());
                            assertEquals(32, pattern.getHeight());
                            for (int y = 0; y < 32; y++) {
                                for (int x = 0; x < 64; x++) {
                                    if (base.getPixel(x, y) >>> 24 != 0) {
                                        assertNotEquals(128, pattern.getPixel(x, y) & 0xFF,
                                                family + " has nothing at " + x + "," + y + " of " + sheet);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void theModsOwnSheetsTakeTheFinish() throws IOException {
        try (MultiPackResourceManager manager = manager()) {
            for (Identifier layer : wornLayers()) {
                for (String material : List.of("wood", "stone", "iron", "vibranium_allthemodium_alloy")) {
                    try (NativeImage painted = finish(manager, sheet(layer, EquipmentClientInfo.LayerType.HUMANOID), id(material))) {
                        assertNotNull(painted, material + " on " + layer);
                    }
                }
            }
        }
    }

    @Test
    void aMaterialFromElsewhereKeepsTheFlatTint() throws IOException {
        try (MultiPackResourceManager manager = manager()) {
            Identifier elsewhere = Identifier.fromNamespaceAndPath("somepack", "wood");
            assertNull(WornMaterials.finish(manager, index(), new WornMaterials.Key(PLATING, elsewhere, -1, -1)));
            assertNull(WornMaterials.finish(manager, index(), new WornMaterials.Key(PLATING, id("not_a_material"), -1, -1)));
            assertNull(WornMaterials.key(index(), PLATING, id("wood"), material -> 0));
        }
    }

    /** The Legacy pack's tools have no finish, so its armor has none: an empty index answers no material. */
    @Test
    void legacyArtKeepsTheFlatTint() throws IOException {
        try (MultiPackResourceManager manager = manager()) {
            assertNull(WornMaterials.finish(manager, WornMaterials.Index.EMPTY,
                    WornMaterials.key(WornMaterials.Index.EMPTY, PLATING, id("wood"), WornMaterialsTest::color)));
        }
    }

    /** A server's datapack may recolor a material, or only one of an alloy's metals: each needs a texture of its own. */
    @Test
    void anotherColorIsAnotherTexture() throws IOException {
        WornMaterials.Index index = index();
        Identifier alloy = id("vibranium_allthemodium_alloy");
        for (Identifier recolored : List.of(id("vibranium"), id("allthemodium"))) {
            assertNotEquals(WornMaterials.key(index, PLATING, alloy, WornMaterialsTest::color),
                    WornMaterials.key(index, PLATING, alloy, material -> material.equals(recolored) ? 0xFF123456 : color(material)));
        }
        assertNotEquals(WornMaterials.key(index, PLATING, id("wood"), WornMaterialsTest::color),
                WornMaterials.key(index, PLATING, id("wood"), material -> 0xFF123456));
        assertEquals(WornMaterials.key(index, PLATING, alloy, WornMaterialsTest::color),
                WornMaterials.key(index, PLATING, alloy, WornMaterialsTest::color));
    }

    @Test
    void aBrokenListLeavesTheFlatTint() throws IOException {
        List<String> broken = List.of("", "[]", "{", "{}", "{\"families\": {}, \"materials\": {\"wood\": null}}",
                "{\"families\": {\"wood\": 1}, \"materials\": {}}",
                "{\"families\": {}, \"materials\": {}, \"alloys\": {\"a\": []}}",
                "{\"families\": {}, \"materials\": {}, \"alloys\": {\"a\": [\"b\"]}}",
                "{\"families\": {}, \"materials\": {}, \"alloys\": {\"a\": [\"Not An Id!\", \"b\"]}}");
        for (int i = 0; i < broken.size(); i++) {
            Path pack = packs.resolve("broken" + i);
            Path list = pack.resolve("assets/forgeweave/" + WornMaterials.INDEX.getPath());
            Files.createDirectories(list.getParent());
            Files.writeString(list, broken.get(i));
            try (MultiPackResourceManager manager = manager(pack)) {
                assertEquals(WornMaterials.Index.EMPTY, WornMaterials.Index.read(manager), broken.get(i));
            }
        }
        try (MultiPackResourceManager manager = manager()) {
            assertEquals(index(), WornMaterials.Index.read(manager));
        }
    }

    @Test
    void aSheetAResourcePackRedrewKeepsTheFlatTint() throws IOException {
        Path pack = pack("redrawn", PLATING, 128);
        try (MultiPackResourceManager manager = manager(pack)) {
            assertNull(finish(manager, PLATING, id("wood")));
            assertNull(finish(manager, PLATING, id("iron")));
            try (NativeImage other = finish(manager, LEGGINGS, id("wood"))) {
                assertNotNull(other, "a sheet the pack left alone still has the finish");
            }
        }
    }

    @Test
    void aPackThatShipsItsPatternGetsTheFinishOnItsOwnSheet() throws IOException {
        Path pack = pack("both", PLATING, 128);
        write(pack, WornMaterials.pattern("wood", PLATING), 64);
        try (MultiPackResourceManager manager = manager(pack); NativeImage painted = finish(manager, PLATING, id("wood"))) {
            assertNotNull(painted);
            assertEquals(128, painted.getWidth(), "the pack's resolution");
        }
    }

    @Test
    void aPackMayRedrawOnlyThePattern() throws IOException {
        Path pack = pack("pattern", WornMaterials.pattern("wood", PLATING), 64);
        try (MultiPackResourceManager manager = manager(pack); NativeImage painted = finish(manager, PLATING, id("wood"))) {
            assertNotNull(painted);
        }
    }

    private static NativeImage finish(MultiPackResourceManager manager, Identifier sheet, Identifier material)
            throws IOException {
        return WornMaterials.finish(manager, index(), WornMaterials.key(index(), sheet, material, WornMaterialsTest::color));
    }

    /** A finish's tool strengths as a pattern stores them; the neutral gray for a metal, both ends for an alloy. */
    private static int[] toolGrays(String finish) {
        if (finish.equals("alloy")) {
            return new int[] {0, 255};
        }
        float[] strengths = TOOL_STRENGTHS.get(finish);
        return strengths == null ? new int[] {128}
                : new int[] {Math.round(strengths[0] * 128), Math.round(strengths[1] * 128)};
    }

    /** The grays a pattern has where the armor's boxes are; it is neutral everywhere else. */
    private static Set<Integer> patternGrays(String finish, Identifier sheet) throws IOException {
        try (NativeImage pattern = read(asset(WornMaterials.pattern(finish, sheet)))) {
            return Arrays.stream(pattern.getPixels()).mapToObj(pixel -> pixel & 0xFF)
                    .filter(gray -> gray != 128).collect(Collectors.toSet());
        }
    }

    private static NativeImage paintFlat(NativeImage base, WornMaterials.Index index, String material, int gray) {
        List<Identifier> tints = index.alloys().getOrDefault(material, List.of(id(material)));
        try (NativeImage flat = new NativeImage(1, 1, false)) {
            flat.setPixel(0, 0, 0xFF000000 | gray * 0x010101);
            return WornMaterials.paint(base, flat, index.families().get(index.materials().get(material)),
                    color(tints.getFirst()), color(tints.getLast()), tints.size() > 1);
        }
    }

    /** Both sides round, a pattern stores its strength in steps of 1/128, and the shine of a dark metal multiplies the rest. */
    private static boolean near(int a, int b) {
        if (a >>> 24 != b >>> 24) {
            return false;
        }
        for (int shift = 0; shift < 24 && a >>> 24 != 0; shift += 8) {
            if (Math.abs((a >> shift & 0xFF) - (b >> shift & 0xFF)) > 4) {
                return false;
            }
        }
        return true;
    }

    private static List<Identifier> wornLayers() {
        return Stream.concat(ArmorPieceItem.PLATE_LAYERS.stream(), ArmorPieceItem.HEAVY_LAYERS.stream())
                .filter(layer -> !layer.equals(ArmorPieceItem.MARKS_LAYER)).toList();
    }

    private static Identifier sheet(Identifier layer, EquipmentClientInfo.LayerType type) {
        return new EquipmentClientInfo.Layer(layer).getTextureLocation(type);
    }

    private static Set<String> materials() throws IOException {
        try (Stream<Path> files = Files.list(MATERIALS)) {
            return files.map(file -> file.getFileName().toString().replace(".json", "")).collect(Collectors.toSet());
        }
    }

    private static int color(Identifier material) {
        try {
            JsonObject json = JsonParser.parseString(Files.readString(MATERIALS.resolve(material.getPath() + ".json")))
                    .getAsJsonObject();
            return 0xFF000000 | Integer.parseInt(json.get("color").getAsString().substring(1), 16);
        } catch (IOException exception) {
            return 0;
        }
    }

    private static WornMaterials.Index index() throws IOException {
        try (Reader reader = Files.newBufferedReader(asset(WornMaterials.INDEX))) {
            return WornMaterials.Index.parse(JsonParser.parseReader(reader).getAsJsonObject());
        }
    }

    private Path pack(String name, Identifier file, int width) throws IOException {
        Path pack = packs.resolve(name);
        write(pack, file, width);
        return pack;
    }

    private static void write(Path pack, Identifier file, int width) throws IOException {
        Path target = pack.resolve("assets/" + file.getNamespace() + "/" + file.getPath());
        Files.createDirectories(target.getParent());
        try (NativeImage image = new NativeImage(width, width / 2, false)) {
            image.fillRect(0, 0, width, width / 2, 0xFFA0A0A0);
            image.writeToFile(target);
        }
    }

    private static MultiPackResourceManager manager(Path... overrides) {
        List<PackResources> stack = new ArrayList<>();
        stack.add(resources("mod/forgeweave", RESOURCES));
        for (Path override : overrides) {
            stack.add(resources("file/" + override.getFileName(), override));
        }
        return new MultiPackResourceManager(PackType.CLIENT_RESOURCES, stack);
    }

    private static PackResources resources(String name, Path root) {
        return new PathPackResources(new PackLocationInfo(name, Component.literal(name), PackSource.DEFAULT, Optional.empty()), root);
    }

    private static NativeImage read(Path png) throws IOException {
        try (InputStream stream = Files.newInputStream(png)) {
            return NativeImage.read(stream);
        }
    }

    private static Path asset(Identifier file) {
        return RESOURCES.resolve("assets/" + file.getNamespace() + "/" + file.getPath());
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("forgeweave", path);
    }

    private static Path projectRoot() {
        for (Path candidate = Path.of("").toAbsolutePath(); candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found)");
    }
}
