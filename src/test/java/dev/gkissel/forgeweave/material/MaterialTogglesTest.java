package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.config.LoadedServerConfig;
import dev.gkissel.forgeweave.menu.ContentFamilies;

/**
 * Issue #1336: which items and fluids the two material toggles hide, that nothing sharing a name with
 * one of those materials goes with it, and that nothing outside the groups needs one of their metals
 * to be made. {@code MaterialToggleGameTests} covers the stations; {@code BookMaterialTogglesTest} the
 * guide book.
 */
class MaterialTogglesTest {

    /**
     * Named like a gated material, and 1.12's own (or vanilla-made): these stay on. So does Cataclysm's ancient
     * metal, which has nothing to do with our ancient.
     */
    private static final Set<String> SHARED_NAMES = Set.of(
            "seared_stone", "necrotic_bone", "molten_emerald", "flowing_molten_emerald", "molten_emerald_bucket",
            "molten_seared_stone", "flowing_molten_seared_stone", "molten_seared_stone_bucket",
            "molten_ancient_metal", "flowing_molten_ancient_metal", "molten_ancient_metal_bucket");

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void loadDefaults() throws ReflectiveOperationException {
        LoadedServerConfig.load();
    }

    @AfterEach
    void unload() {
        LoadedServerConfig.unload();
    }

    private static Set<String> hiddenItems() {
        // The registry rather than ForgeweaveItems, whose register the molten buckets are not in.
        return BuiltInRegistries.ITEM.stream()
                .filter(item -> !ContentFamilies.itemEnabled(item))
                .map(item -> BuiltInRegistries.ITEM.getKey(item).getPath())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> hiddenFluids() {
        return BuiltInRegistries.FLUID.stream()
                .filter(fluid -> !MaterialFamily.fluidEnabled(fluid))
                .map(fluid -> BuiltInRegistries.FLUID.getKey(fluid).getPath())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void bothAreOnByDefaultAndHideNothing() {
        assertTrue(ForgeweaveConfig.MODERN_MATERIALS.get() && ForgeweaveConfig.TRACK_B_MATERIALS.get());
        assertEquals(Set.of(), hiddenItems());
        assertEquals(Set.of(), hiddenFluids());
    }

    @Test
    void theModernToggleHidesFourMetalFamiliesTheBoardAndFourMoreBuckets() {
        ForgeweaveConfig.MODERN_MATERIALS.set(false);
        Set<String> hidden = hiddenItems();
        // Four metals at ingot, nugget, block, bucket and eight forms; the nahuatl board; four buckets.
        assertEquals(4 * 12 + 1 + 4, hidden.size(), hidden.toString());
        assertTrue(hidden.containsAll(Set.of("rose_gold_ingot", "hepatizon_block", "queens_slime_gear",
                "molten_amethyst_bronze_bucket", "nahuatl_board", "molten_basalt_bucket",
                "molten_netherite_scrap_bucket")), hidden.toString());
        assertEquals(2 * 8, hiddenFluids().size(), hiddenFluids().toString());
        assertTrue(MaterialFamily.materialEnabled(id("truesteel")) && !MaterialFamily.materialEnabled(id("chorus")));
    }

    @Test
    void theTrackBToggleHidesTheOresAndAlloysAndNoCompatAlloy() {
        ForgeweaveConfig.TRACK_B_MATERIALS.set(false);
        Set<String> hidden = hiddenItems();
        // Fulmenite's 12, 18 for each other ore, 12 for each of the 19 alloys.
        assertEquals(12 + 10 * 18 + 19 * 12, hidden.size(), hidden.toString());
        assertEquals(2 * 30, hiddenFluids().size(), hiddenFluids().toString());
        assertTrue(hidden.containsAll(Set.of("fulmenite_crystal", "raw_murkiron", "raw_murkiron_block", "warspar_ore",
                "resonite_clump", "atomic_matter_alloy_ingot")), hidden.toString());
        for (String compat : List.of("alumite_ingot", "osmiridium_ingot", "duskweld_ingot", "voidweld_block", "brimspar_crystal")) {
            assertFalse(hidden.contains(compat), compat + " is in neither group");
        }
        assertTrue(MaterialFamily.materialEnabled(id("rose_gold")) && !MaterialFamily.materialEnabled(id("truesteel")));
    }

    /**
     * Every item and fluid named after a gated material is hidden, except the ones listed above that
     * only share the name. A new item of one of these metals that the tables miss fails here.
     */
    @Test
    void classicHidesEverythingNamedAfterAGatedMaterialExceptWhatOnlySharesTheName() {
        ForgeweaveConfig.CLASSIC.set(true);
        List<String> names = Stream.of(MaterialFamily.values()).flatMap(family -> family.materials().stream()).toList();
        Set<String> named = Stream.concat(
                        BuiltInRegistries.ITEM.keySet().stream(),
                        BuiltInRegistries.FLUID.keySet().stream())
                .filter(id -> id.getNamespace().equals("forgeweave"))
                .map(ResourceLocation::getPath)
                .filter(path -> names.stream().anyMatch(name -> ("_" + path + "_").contains("_" + name + "_")))
                .collect(Collectors.toCollection(TreeSet::new));
        Set<String> hidden = new TreeSet<>(hiddenItems());
        hidden.removeIf(path -> names.stream().noneMatch(name -> ("_" + path + "_").contains("_" + name + "_")));
        hidden.addAll(hiddenFluids());
        assertTrue(named.containsAll(SHARED_NAMES), "the shared names must be real: " + named);
        named.removeAll(SHARED_NAMES);
        assertEquals(named, hidden);
        assertTrue(MaterialFamily.itemEnabled(ResourceLocation.withDefaultNamespace("netherite_ingot"))
                && MaterialFamily.itemEnabled(ResourceLocation.withDefaultNamespace("emerald_block")),
                "vanilla items are never gated");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static List<Path> json(String... folders) throws IOException {
        List<Path> found = new ArrayList<>();
        for (String folder : folders) {
            try (Stream<Path> files = Files.walk(projectRoot().resolve(folder))) {
                files.filter(path -> path.toString().endsWith(".json")).forEach(found::add);
            }
        }
        return found;
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    /** The item, fluid or tag names under {@code json}, wherever they sit. */
    private static void names(JsonElement json, List<String> into) {
        if (json instanceof JsonObject object) {
            object.entrySet().stream().filter(entry -> !entry.getKey().equals("neoforge:conditions"))
                    .forEach(entry -> names(entry.getValue(), into));
        } else if (json instanceof JsonArray array) {
            array.forEach(element -> names(element, into));
        } else if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            into.add(json.getAsString());
        }
    }

    /** Whether {@code name} is a gated item or fluid, or a {@code c:} tag of a gated metal. */
    private static boolean gated(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name.startsWith("#") ? name.substring(1) : name);
        if (id == null) {
            return false;
        }
        if (id.getNamespace().equals("c") && id.getPath().indexOf('/') > 0) {
            String metal = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
            return MaterialFamily.ofItem(id(metal + "_ingot")) != null;
        }
        return MaterialFamily.ofItem(id) != null || !MaterialFamily.fluidEnabled(id);
    }

    /** A recipe that makes a gated item under a plain vanilla type would ignore the toggle. */
    @Test
    void everyCraftingRecipeForAGatedItemIsAGatedRecipe() throws IOException {
        int gatedRecipes = 0;
        for (Path file : json("src/generated/resources/data/forgeweave/recipe")) {
            JsonObject recipe = read(file);
            String type = recipe.get("type").getAsString();
            if (!(recipe.get("result") instanceof JsonObject result) || !result.has("id")
                    || !(type.startsWith("minecraft:") || type.startsWith("forgeweave:"))) {
                continue;
            }
            if (MaterialFamily.ofItem(ResourceLocation.parse(result.get("id").getAsString())) != null) {
                assertTrue(type.equals("forgeweave:gated_shaped") || type.equals("forgeweave:gated_shapeless"),
                        file + " is a plain " + type);
                gatedRecipes++;
            }
        }
        assertTrue(gatedRecipes > 300, "expected the block, dust and plate recipes, saw " + gatedRecipes);
    }

    /**
     * Nothing upstream had may become unobtainable because its recipe takes a gated metal. The strong
     * form holds, so that is what is pinned: no alloy, no casting row and no crafting recipe whose own
     * result stays on takes a gated item or fluid at all, a modifier included. The one alloy that
     * comes close is knightslime, whose seared stone fluid keeps flowing for it.
     */
    @Test
    void nothingThatStaysOnNeedsAGatedMetal() throws IOException {
        ForgeweaveConfig.CLASSIC.set(true);
        String data = "src/main/resources/data/forgeweave/forgeweave/";
        List<String> stuck = new ArrayList<>();
        for (Path file : json(data + "alloy_recipe", data + "casting_recipe", data + "modifier_recipe",
                "src/generated/resources/data/forgeweave/recipe", "src/main/resources/data/forgeweave/recipe")) {
            JsonObject recipe = read(file);
            List<String> made = new ArrayList<>();
            for (String key : List.of("result", "results", "output", "outputs")) {
                if (recipe.has(key)) {
                    names(recipe.remove(key), made);
                }
            }
            // Vanilla's own amethyst, basalt and netherite have their vanilla sources either way, and only other
            // mods make a netherite nugget, plate or gear, each with a recipe of its own.
            boolean stays = made.stream().noneMatch(MaterialTogglesTest::gated)
                    && made.stream().filter(name -> name.indexOf(':') > 0)
                            .noneMatch(name -> name.startsWith("minecraft:") || name.matches("c:(nuggets|plates|gears)/netherite"))
                    && made.stream().noneMatch(name -> MaterialFamily.of(tryParse(name)) != null);
            if (stays) {
                List<String> taken = new ArrayList<>();
                names(recipe, taken);
                taken.stream().filter(MaterialTogglesTest::gated)
                        .forEach(name -> stuck.add(file.getFileName() + " takes " + name));
            }
        }
        assertEquals(List.of(), stuck);
        JsonObject knightslime = read(projectRoot().resolve(data + "alloy_recipe/knightslime.json"));
        List<String> inputs = new ArrayList<>();
        names(knightslime.get("inputs"), inputs);
        assertTrue(inputs.contains("forgeweave:molten_seared_stone"), inputs.toString());
    }

    private static ResourceLocation tryParse(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        return id == null ? id("none") : id;
    }

    /** A row in another mod's machine that makes a gated metal carries that metal's toggle, and no other does. */
    @Test
    void everyMachineRowForAGatedMetalCarriesItsToggle() throws IOException {
        int rows = 0;
        for (Path file : json("src/main/resources/data/forgeweave/recipe", "src/generated/resources/data/forgeweave/recipe/compat")) {
            JsonObject recipe = read(file);
            List<String> made = new ArrayList<>();
            for (String key : List.of("result", "results", "output", "outputs")) {
                if (recipe.has(key)) {
                    names(recipe.get(key), made);
                }
            }
            Set<String> expected = made.stream().filter(MaterialTogglesTest::gatedByName)
                    .map(name -> groupOf(name) == MaterialFamily.MODERN ? "modernMaterials" : "trackBMaterials")
                    .collect(Collectors.toCollection(TreeSet::new));
            Set<String> found = new TreeSet<>();
            if (recipe.get("neoforge:conditions") instanceof JsonArray conditions) {
                conditions.forEach(condition -> {
                    if (condition.getAsJsonObject().has("toggle")) {
                        found.add(condition.getAsJsonObject().get("toggle").getAsString());
                    }
                });
            }
            found.retainAll(Set.of("modernMaterials", "trackBMaterials"));
            assertEquals(expected, found, file.toString());
            rows += expected.size();
        }
        assertTrue(rows > 200, "expected every generated machine row, saw " + rows);
    }

    private static boolean gatedByName(String name) {
        return groupOf(name) != null;
    }

    private static MaterialFamily groupOf(String name) {
        ResourceLocation id = tryParse(name);
        return id.getNamespace().equals("c") && id.getPath().indexOf('/') > 0
                ? MaterialFamily.ofItem(id(id.getPath().substring(id.getPath().lastIndexOf('/') + 1) + "_ingot"))
                : MaterialFamily.ofItem(id);
    }
}
