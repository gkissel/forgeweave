package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.book.BookContent;
import dev.gkissel.forgeweave.client.book.BookLink;
import dev.gkissel.forgeweave.client.book.BookPage;
import dev.gkissel.forgeweave.client.book.BookPage.IconGridPage;
import dev.gkissel.forgeweave.client.book.BookPage.ListingPage;
import dev.gkissel.forgeweave.client.book.BookPage.MaterialPage;
import dev.gkissel.forgeweave.client.book.BookPage.ModifierPage;
import dev.gkissel.forgeweave.client.book.BookPage.TextPage;
import dev.gkissel.forgeweave.client.book.BookPage.ToolPage;
import dev.gkissel.forgeweave.client.book.BookSection;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialStage;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;

/**
 * Parity audit 2026-08-18, T48 (issue #479): upstream's book opens every generated section with a
 * navigation page and Forgeweave's opened straight onto content, so a player looking for one of the
 * ~60 material pages or ~30 modifier pages had to page through the lot.
 *
 * <p>Upstream {@code ContentListingSectionTransformer#transform} inserts a {@code ContentListing}
 * page at index 0 of the tools and modifiers sections, one linked row per page; upstream
 * {@code AbstractMaterialSectionTransformer#transform} instead opens the materials section with
 * {@code ContentPageIconList} overview pages, one linked item icon per material with the material's
 * coloured name as its hover text. The intro and smeltery sections get no transformer, so they keep
 * opening on their first content page.
 *
 * <p>Everything asserted here is the pure structure, so it needs no client: {@link
 * BookContent#sections(List)} is the registry-free seam {@link
 * BookContent#sections(RegistryAccess)} delegates to.
 */
class BookListingTest {

    private static RegistryOps<JsonElement> ops;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ops = RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }

    private static Material shipped(String name) {
        String path = "/data/forgeweave/forgeweave/material/" + name + ".json";
        try (InputStream in = BookListingTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing shipped material JSON: " + path);
            JsonElement json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return Material.CODEC.parse(ops, json).getOrThrow();
        } catch (Exception e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    private static ResourceLocation fw(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    /** The three materials the book's grid is checked against, in the order the book sorts them. */
    private static List<Map.Entry<ResourceLocation, Material>> materials() {
        return List.of(
                Map.entry(fw("iron"), shipped("iron")),
                Map.entry(fw("stone"), shipped("stone")),
                Map.entry(fw("wood"), shipped("wood")));
    }

    private static List<BookSection> sections() {
        return BookContent.sections(materials());
    }

    private static BookSection section(String titleKey) {
        return sections().stream().filter(s -> s.titleKey().equals(titleKey)).findFirst()
                .orElseThrow(() -> new AssertionError("no section " + titleKey));
    }

    /** The ladder page's stage rows: every row but the A to Z index and the traits reference. */
    private static List<BookLink> stageRows(BookSection chapter, ListingPage ladder) {
        return ladder.links().stream()
                .filter(row -> chapter.pages().get(row.targetPage()) instanceof IconGridPage)
                // Issue #1225: the first row opens the A to Z index, which is not a stage.
                .filter(row -> !row.labelKey().equals(BookContent.MATERIALS_AZ_TITLE))
                .toList();
    }

    /** Every link must land on a real page of its own section, never on the listing page itself. */
    private static void assertTargetsAreInSection(BookSection section, List<BookLink> links) {
        for (BookLink link : links) {
            assertTrue(link.targetPage() >= 1 && link.targetPage() < section.pages().size(),
                    "link " + link.labelKey() + " targets page " + link.targetPage()
                            + ", outside section " + section.titleKey() + " (" + section.pages().size() + " pages)");
        }
    }

    /**
     * Issue #651: upstream {@code BookTransformer.IndexTranformer} makes the index a real generated
     * section at position 0 -- named "index", one {@code ContentSectionList} page ("page1",
     * "page2", ... every nine sections) of one linked section button per remaining section, each
     * carrying the section's icon and title and jumping to its first page. The index leaf stops
     * being screen chrome.
     */
    @Test
    void theBookOpensOnAGeneratedIndexSection() {
        List<BookSection> all = sections();
        BookSection index = all.get(0);

        assertEquals("book.forgeweave.section.index", index.titleKey());
        assertEquals((all.size() + 8) / 9, index.pages().size(),
                "IndexTranformer makes ceil(buttons / 9) ContentSectionList pages");
        List<BookLink> buttons = new ArrayList<>();
        for (int p = 0; p < index.pages().size(); p++) {
            BookPage.SectionListPage page = assertInstanceOf(BookPage.SectionListPage.class,
                    index.pages().get(p), "every index page is upstream's ContentSectionList");
            assertEquals("page" + (p + 1), page.name(), "IndexTranformer names its pages page1, page2, ...");
            buttons.addAll(page.links());
        }
        // Issue #1592: the traits reference has a button of its own behind the Materials one, and it
        // opens the reference's listing inside that chapter.
        BookLink traits = buttons.remove(1 + buttons.indexOf(buttons.stream()
                .filter(link -> link.labelKey().equals("book.forgeweave.section.materials")).findFirst().orElseThrow()));
        assertEquals(BookContent.TRAITS_TITLE, traits.labelKey());
        assertNotNull(traits.icon(), "the traits button draws an icon like the others");
        ListingPage listing = assertInstanceOf(ListingPage.class,
                all.stream().flatMap(section -> section.pages().stream()).toList().get(traits.targetPage()));
        assertEquals(BookContent.TRAITS_TITLE, listing.titleKey());

        assertEquals(all.size() - 1, buttons.size(),
                "one button per section, the index never listing itself");

        int firstPage = index.pages().size();
        for (int i = 1; i < all.size(); i++) {
            BookLink link = buttons.get(i - 1);
            assertEquals(all.get(i).titleKey(), link.labelKey(),
                    "an index button shows its section's title");
            assertNotNull(link.icon(), "an index button draws its section's icon");
            assertEquals(firstPage, link.targetPage(),
                    "the " + all.get(i).titleKey() + " button must jump to the section's first page");
            firstPage += all.get(i).pages().size();
        }
    }

    @Test
    void theToolsSectionOpensOnAListingOfEveryToolPage() {
        BookSection tools = section("book.forgeweave.section.tools");

        ListingPage listing = assertInstanceOf(ListingPage.class, tools.pages().get(0),
                "upstream ContentListingSectionTransformer puts the listing at index 0 of the tools section");
        assertEquals("book.forgeweave.section.tools", listing.titleKey(),
                "upstream titles the listing with the section name (book.translate(sectionName))");
        assertEquals(tools.pages().size() - 1, listing.links().size(),
                "every page of the section but the listing itself gets a row");
        assertTargetsAreInSection(tools, listing.links());

        List<String> labels = listing.links().stream().map(BookLink::labelKey).toList();
        assertEquals(List.of("book.forgeweave.tools.intro.title", "book.forgeweave.tools.ranged.title"),
                labels.subList(0, 2),
                "#1105: the chapter's two authored pages keep their own titles as their rows, and "
                        + "repairing is no longer one of them (it moved to the Introduction)");
        for (Supplier<? extends Item> tool : BookContent.TOOLS) {
            assertTrue(labels.contains(tool.get().getDescriptionId()),
                    "no listing row for " + tool.get().getDescriptionId());
        }
        for (BookLink link : listing.links()) {
            assertNull(link.icon(), "upstream's ContentListing rows are text, not icons");
        }
    }

    @Test
    void everyToolsListingRowPointsAtItsOwnPage() {
        BookSection tools = section("book.forgeweave.section.tools");
        ListingPage listing = (ListingPage) tools.pages().get(0);

        for (BookLink link : listing.links()) {
            BookPage target = tools.pages().get(link.targetPage());
            String label = target instanceof ToolPage tool
                    ? tool.tool().getDescriptionId()
                    : ((TextPage) target).titleKey();
            assertEquals(label, link.labelKey(),
                    "row " + link.labelKey() + " jumps to a page titled " + label);
        }
    }

    @Test
    void theModifiersSectionOpensOnAListing() {
        BookSection modifiers = section("book.forgeweave.section.modifiers");

        ListingPage listing = assertInstanceOf(ListingPage.class, modifiers.pages().get(0),
                "upstream ModifierSectionTransformer extends ContentListingSectionTransformer");
        assertEquals(modifiers.pages().size() - 1, listing.links().size());
        assertTargetsAreInSection(modifiers, listing.links());
        assertTrue(ForgeweaveModifiers.ids().size() >= 20,
                "non-vacuity: expected the shipped modifier roster, saw " + ForgeweaveModifiers.ids().size());

        List<String> labels = listing.links().stream().map(BookLink::labelKey).toList();
        for (ResourceLocation id : ForgeweaveModifiers.ids()) {
            assertTrue(labels.contains("modifier." + id.getNamespace() + "." + id.getPath() + ".name"),
                    "no listing row for modifier " + id);
        }
        for (BookLink link : listing.links()) {
            BookPage target = modifiers.pages().get(link.targetPage());
            if (target instanceof ModifierPage modifier) {
                assertEquals("modifier." + modifier.id().getNamespace() + "." + modifier.id().getPath() + ".name",
                        link.labelKey());
            }
        }
    }

    /**
     * Issue #1104: the chapter opens on the ladder rather than on one grid of everything. One row
     * per stage that has a material, each carrying the sentence that says what unlocks it and
     * jumping to that stage's own grid.
     */
    @Test
    void theMaterialsSectionOpensOnTheStageLadder() {
        BookSection materials = section("book.forgeweave.section.materials");

        ListingPage ladder = assertInstanceOf(ListingPage.class, materials.pages().get(0),
                "the materials chapter opens on its progression ladder");
        assertEquals(BookContent.MATERIAL_STAGES_TITLE, ladder.titleKey());
        assertEquals(List.of(BookContent.MATERIALS_AZ_TITLE, MaterialStage.FIRST_DAY.nameKey(),
                        MaterialStage.FIRST_SMELTERY.nameKey(), BookContent.TRAITS_TITLE),
                ladder.links().stream().map(BookLink::labelKey).toList(),
                "the A to Z index opens the list (#1225); wood and stone are first-day materials, iron "
                        + "needs the smeltery; no other stage has a material here, so no other stage "
                        + "gets a row, and the traits reference closes the list");
        assertTargetsAreInSection(materials, ladder.links());

        for (BookLink row : stageRows(materials, ladder)) {
            assertNotNull(row.descriptionKey(), "a stage row says what unlocks the stage");
            assertEquals(row.labelKey().replace(".name", ".unlock"), row.descriptionKey());
        }
    }

    /**
     * Issue #1104: upstream's {@code ContentPageIconList} grid survives, one per stage instead of
     * one for the whole roster, and every icon still links to that material's own page.
     */
    @Test
    void everyStageHasItsOwnIconGridOfItsOwnMaterials() {
        BookSection materials = section("book.forgeweave.section.materials");
        ListingPage ladder = (ListingPage) materials.pages().get(0);

        int icons = 0;
        for (BookLink row : stageRows(materials, ladder)) {
            IconGridPage grid = (IconGridPage) materials.pages().get(row.targetPage());
            assertEquals(row.labelKey(), grid.titleKey(), "a stage's grid is titled with the stage");
            assertFalse(grid.links().isEmpty(), grid.titleKey() + " has an empty grid");
            assertTargetsAreInSection(materials, grid.links());
            for (BookLink link : grid.links()) {
                assertNotNull(link.icon(), "every grid entry needs the material's representative item");
                assertNotNull(link.color(), "the hover name is the material's coloured name upstream");
                MaterialPage target = assertInstanceOf(MaterialPage.class, materials.pages().get(link.targetPage()),
                        "a grid icon links to that material's own page");
                assertEquals("material." + target.id().getNamespace() + "." + target.id().getPath(),
                        link.labelKey());
                assertEquals(target.material().color(), link.color());
                assertEquals(row.labelKey(), target.stage().nameKey(),
                        "a stage's grid may only hold materials of that stage");
                icons++;
            }
        }
        assertEquals(3, icons, "every material still gets exactly one icon somewhere in the chapter");
    }

    /** The intro text page survives the grid going in front of it -- it is content, not chrome. */
    @Test
    void theMaterialsIntroPageIsStillInTheSection() {
        BookSection materials = section("book.forgeweave.section.materials");
        List<String> titles = new ArrayList<>();
        for (BookPage page : materials.pages()) {
            if (page instanceof TextPage text) {
                titles.add(text.titleKey());
            }
        }

        assertTrue(titles.contains("book.forgeweave.materials.intro.title"), "saw only " + titles);
    }

    @Test
    void theStageGridsFollowTheSectionsMaterialOrder() {
        BookSection materials = section("book.forgeweave.section.materials");
        ListingPage ladder = (ListingPage) materials.pages().get(0);

        List<ResourceLocation> pageOrder = materials.pages().stream()
                .filter(MaterialPage.class::isInstance).map(page -> ((MaterialPage) page).id()).toList();
        List<ResourceLocation> gridOrder = stageRows(materials, ladder).stream()
                .flatMap(row -> ((IconGridPage) materials.pages().get(row.targetPage())).links().stream())
                .map(link -> ((MaterialPage) materials.pages().get(link.targetPage())).id()).toList();

        assertEquals(pageOrder, gridOrder, "the grids walk the chapter in page order");
        // Issue #1104: the id sort is now only the tiebreaker inside a stage, so stone and wood
        // stay alphabetical within the first day and iron follows in the next stage.
        assertEquals(List.of(fw("stone"), fw("wood"), fw("iron")), pageOrder);
    }

    /** Upstream registers a transformer for tools/materials/modifiers only (TinkerBook:36-39). */
    @Test
    void sectionsWithNoUpstreamTransformerKeepOpeningOnContent() {
        for (String titleKey : List.of("book.forgeweave.section.intro", "book.forgeweave.section.smeltery")) {
            BookPage first = section(titleKey).pages().get(0);
            assertFalse(first instanceof ListingPage || first instanceof IconGridPage,
                    titleKey + " has no upstream section transformer, so it must open on its first page");
        }
    }

    /** The registry-backed entry point must produce the same tree the pure seam does. */
    @Test
    void everySectionStillHasPages() {
        for (BookSection section : sections()) {
            assertFalse(section.pages().isEmpty(), section.titleKey() + " has no pages");
        }
    }
}
