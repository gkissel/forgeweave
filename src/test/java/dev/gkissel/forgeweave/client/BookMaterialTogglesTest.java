package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.gkissel.forgeweave.client.book.BookContent;
import dev.gkissel.forgeweave.client.book.BookLink;
import dev.gkissel.forgeweave.client.book.BookPage;
import dev.gkissel.forgeweave.client.book.BookSection;
import dev.gkissel.forgeweave.client.book.MiningLadder;
import dev.gkissel.forgeweave.client.book.SavedPage;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.config.LoadedServerConfig;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.material.MaterialStage;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;

/**
 * Issue #1336: the guide book with either material group, or both, switched off. Whatever the
 * combination, no chapter is empty, no link leads anywhere but to its own page, no text names a
 * material that is gone, and each chapter still ends by naming the next.
 */
class BookMaterialTogglesTest {

    /**
     * Names in {@link MaterialFamily#MODERN} that a text may still use, because they are also a vanilla
     * item, a modifier or a 1.12 thing: the Emerald and Netherite modifiers, seared stone the block.
     */
    private static final Set<String> SHARED_WORDS = Set.of("diamond", "emerald", "netherite", "seared_stone", "ancient", "necrotic_bone",
            "leather", "bamboo", "phantom_membrane", "wool");

    private static List<Map.Entry<ResourceLocation, Material>> materials;
    private static MaterialStage.Lookup stages;
    private static JsonObject lang;

    @BeforeAll
    static void readTheShippedData() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE,
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        materials = new ArrayList<>();
        for (Path file : files("material")) {
            materials.add(Map.entry(id(file.getFileName().toString().replace(".json", "")),
                    Material.CODEC.parse(ops, read(file)).getOrThrow()));
        }
        materials.sort(Comparator.comparing(entry -> entry.getKey().getPath()));
        List<AlloyRecipe> alloys = new ArrayList<>();
        for (Path file : files("alloy_recipe")) {
            alloys.add(AlloyRecipe.CODEC.parse(ops, read(file)).getOrThrow());
        }
        stages = MaterialStage.Lookup.derive(alloys);
        lang = read(root().resolve("src/generated/resources/assets/forgeweave/lang/en_us.json")).getAsJsonObject();
    }

    @BeforeEach
    void loadDefaults() throws ReflectiveOperationException {
        LoadedServerConfig.load();
    }

    @AfterEach
    void unload() {
        LoadedServerConfig.unload();
    }

    private static Path root() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    private static List<Path> files(String registry) throws IOException {
        try (Stream<Path> files = Files.list(root().resolve("src/main/resources/data/forgeweave/forgeweave").resolve(registry))) {
            return files.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static JsonElement read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static List<BookSection> book() {
        return BookContent.sections(materials, stages);
    }

    private static List<BookLink> links(BookPage page) {
        return switch (page) {
            case BookPage.ListingPage listing -> listing.links();
            case BookPage.IconGridPage grid -> grid.links();
            default -> List.of();
        };
    }

    private static String text(String key) {
        assertTrue(lang.has(key), "no lang entry for " + key);
        return lang.get(key).getAsString();
    }

    @ParameterizedTest
    @CsvSource({"true, true, false", "false, true, false", "true, false, false", "false, false, false", "true, true, true"})
    void theBookHoldsTogetherWithoutTheGroupsThatAreOff(boolean modern, boolean trackB, boolean classic) {
        ForgeweaveConfig.MODERN_MATERIALS.set(modern);
        ForgeweaveConfig.TRACK_B_MATERIALS.set(trackB);
        ForgeweaveConfig.CLASSIC.set(classic);
        List<BookSection> book = book();
        List<Pattern> gone = Stream.of(MaterialFamily.values()).filter(family -> !family.enabled())
                .flatMap(family -> family.materials().stream())
                .filter(name -> !SHARED_WORDS.contains(name))
                .map(name -> Pattern.compile("\\b" + (name.equals("queens_slime") ? "queen's slime" : name.replace('_', ' ')) + "\\b"))
                .toList();

        Set<ResourceLocation> pages = new HashSet<>();
        for (BookSection section : book) {
            assertFalse(section.pages().isEmpty(), section.titleKey() + " is empty");
            Set<String> titles = new HashSet<>();
            for (BookPage page : section.pages()) {
                for (BookLink link : links(page)) {
                    assertTrue(link.targetPage() >= 0 && link.targetPage() < section.pages().size(),
                            link.labelKey() + " leads out of " + section.titleKey());
                    BookPage target = section.pages().get(link.targetPage());
                    if (target instanceof BookPage.MaterialPage material) {
                        assertEquals("material.forgeweave." + material.id().getPath(), link.labelKey());
                    }
                    assertFalse(target instanceof BookPage.IconGridPage grid && grid.links().isEmpty(),
                            link.labelKey() + " leads to an empty grid");
                    if (link.descriptionKey() != null) {
                        assertNamesNothing(gone, link.descriptionKey());
                    }
                }
                if (page instanceof BookPage.MaterialPage material) {
                    pages.add(material.id());
                }
                if (page instanceof BookPage.TextPage written) {
                    assertNamesNothing(gone, written.titleKey());
                    assertNamesNothing(gone, written.textKey());
                    assertTrue(titles.add(text(written.titleKey())),
                            section.titleKey() + " shows two versions of \"" + text(written.titleKey()) + "\"");
                    if (written.ladder() != null) {
                        checkLadder(written.ladder(), gone);
                    }
                }
            }
        }
        long expected = materials.stream().filter(entry -> MaterialFamily.materialEnabled(entry.getKey())).count();
        assertEquals(expected, pages.size(), "one page for each enabled material and no other");
        assertEquals(materials.size() - (MaterialFamily.MODERN.enabled() ? 0 : 19) - (MaterialFamily.TRACK_B.enabled() ? 0 : 30),
                pages.size());
        assertChaptersNameTheNextOne(book);
    }

    private static void assertNamesNothing(List<Pattern> gone, String key) {
        String text = text(key).toLowerCase(Locale.ROOT);
        gone.forEach(name -> assertFalse(name.matcher(text).find(), key + " still names " + name + ": " + text));
    }

    private static void checkLadder(MiningLadder ladder, List<Pattern> gone) {
        List<String> tiers = ladder.rungs().stream().map(MiningLadder.Rung::tier).toList();
        assertEquals(MaterialFamily.TRACK_B.enabled()
                ? List.of("wooden", "stone", "iron", "diamond", "netherite", "hardcinder", "warspar", "resonite")
                : List.of("wooden", "stone", "iron", "diamond", "netherite"), tiers);
        for (MiningLadder.Rung rung : ladder.rungs()) {
            assertFalse(rung.heads().isEmpty() || rung.ores().isEmpty(), rung.tier() + " has nothing to show");
            assertTrue(rung.heads().stream().allMatch(MaterialFamily::materialEnabled), rung.heads().toString());
            assertTrue(rung.ores().stream().allMatch(ore -> MaterialFamily.itemEnabled(ore.item())), rung.ores().toString());
            assertNamesNothing(gone, MiningLadder.NOTE + rung.note());
            String head = rung.heads().get(0).getPath();
            assertTrue(text(MiningLadder.NOTE + rung.note()).toLowerCase(Locale.ROOT).contains(head),
                    rung.note() + " does not name its first head, " + head);
            JsonObject material = material(rung.heads());
            assertTrue(material.get("incorrect_for_tool").getAsString().endsWith("incorrect_for_" + rung.tier() + "_tool"),
                    head + " is not on the " + rung.tier() + " rung");
        }
    }

    private static JsonObject material(List<ResourceLocation> heads) {
        try {
            return read(root().resolve("src/main/resources/data/forgeweave/forgeweave/material/" + heads.get(0).getPath() + ".json"))
                    .getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** {@code BookLangCoverageTest}'s rule, on the pages that are left: section 0 is the generated index. */
    private static void assertChaptersNameTheNextOne(List<BookSection> book) {
        for (int i = 1; i < book.size() - 1; i++) {
            String last = book.get(i).pages().stream().filter(BookPage.TextPage.class::isInstance)
                    .map(page -> ((BookPage.TextPage) page).textKey()).reduce((first, second) -> second).orElseThrow();
            assertTrue(text(last).contains("What next") && text(last).contains(text(book.get(i + 1).titleKey())),
                    last + " must end by naming the next chapter");
        }
    }

    /** A book left open on a page that is now hidden opens on its cover, and on the page again later. */
    @Test
    void aBookmarkOnAHiddenPageOpensTheCover() {
        assertTrue(SavedPage.find(book(), "materials.rose_gold") > 0 && SavedPage.find(book(), "alloys.chains") > 0);
        ForgeweaveConfig.CLASSIC.set(true);
        assertEquals(-1, SavedPage.find(book(), "materials.rose_gold"));
        assertEquals(-1, SavedPage.find(book(), "alloys.chains"));
        assertTrue(SavedPage.find(book(), "materials.cobalt") > 0);
        ForgeweaveConfig.CLASSIC.set(false);
        assertTrue(SavedPage.find(book(), "materials.rose_gold") > 0);
    }
}
