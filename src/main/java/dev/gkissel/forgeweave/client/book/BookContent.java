package dev.gkissel.forgeweave.client.book;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.client.book.BookPage.IconGridPage;
import dev.gkissel.forgeweave.client.book.BookPage.ListingPage;
import dev.gkissel.forgeweave.client.book.BookPage.MaterialPage;
import dev.gkissel.forgeweave.client.book.BookPage.ModifierPage;
import dev.gkissel.forgeweave.client.book.BookPage.SectionListPage;
import dev.gkissel.forgeweave.client.book.BookPage.TextPage;
import dev.gkissel.forgeweave.client.book.BookPage.ToolPage;
import dev.gkissel.forgeweave.client.book.BookStructure.PageDef;
import dev.gkissel.forgeweave.client.book.BookStructure.SectionDef;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.material.MaterialStage;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;

/**
 * Builds the guide book's page tree from the data-driven structure in
 * {@code assets/forgeweave/book/} ({@link BookStructure}, issue #651) plus the registry-generated
 * sections, following the 1.12 book's shipped organization
 * ({@code resources/assets/tconstruct/book/index.json} and its {@code sections/*.json}, NOTICE.md).
 * The static pages' text lives in {@code book.forgeweave.*} lang keys
 * ({@code ForgeweaveLanguageProvider}); the tool, material and modifier listings are generated from
 * Forgeweave's registries at open time -- upstream's {@code ToolSectionTransformer}/
 * {@code MaterialSectionTransformer}/{@code ModifierSectionTransformer} did the same from its
 * registries, so a newly registered material or modifier shows up here without touching this class.
 * The whole book then opens with the generated index section
 * ({@code BookTransformer.IndexTranformer}): one {@code ContentSectionList} page per nine sections,
 * each button jumping to its section's first page.
 *
 * <p>{@code BookLangCoverageTest} walks {@link #staticLangKeys()} and {@link #TOOLS} against the
 * generated {@code en_us.json}, so a page added to the JSON without its lang lines fails the build.
 */
public final class BookContent {

    public static final String TITLE = "book.forgeweave.title";
    public static final String SUBTITLE = "book.forgeweave.subtitle";

    /** The materials chapter's opening page: the progression ladder, one row per stage (#1104). */
    public static final String MATERIAL_STAGES_TITLE = "book.forgeweave.materials.stages";

    /** The traits reference in the materials chapter, its button on the index and its row on the ladder page. */
    public static final String TRAITS_TITLE = "book.forgeweave.materials.traits";
    public static final String TRAITS_INDEX_TEXT = "book.forgeweave.materials.traits_index";

    /** The A to Z index right behind the ladder page, and its row on the ladder page (issue #1225). */
    public static final String MATERIALS_AZ_TITLE = "book.forgeweave.materials.a_to_z";
    public static final String MATERIALS_AZ_INDEX_TEXT = "book.forgeweave.materials.a_to_z_index";

    /**
     * Every assembled tool the book lists, in {@code book/sections/tools.json}'s order -- the 1.12
     * tools section's harvest-then-weapons order ({@code BookToolsOrderTest} pins it). Each entry's
     * page reuses the tool's registered name and its {@code item.forgeweave.<id>.description}
     * Tool Station blurb, so the book and the station tab can never disagree about a tool.
     */
    public static final List<Supplier<? extends Item>> TOOLS = BookStructure.load().sections().stream()
            .filter(section -> section.name().equals("tools"))
            .flatMap(section -> section.pages().stream())
            .filter(page -> page.type().equals("tool"))
            .<Supplier<? extends Item>>map(page -> {
                ResourceLocation id = ResourceLocation.parse(page.item());
                return () -> BuiltInRegistries.ITEM.get(id);
            })
            .toList();

    private BookContent() {
    }

    /** Builds the full section list; needs registry access for the material listing. */
    public static List<BookSection> sections(RegistryAccess registries) {
        return sections(registries, Locale.ROOT);
    }

    /**
     * As {@link #sections(RegistryAccess)}, with the A to Z index sorted under {@code locale}'s
     * collation rules -- the client's own language when the book opens (issue #1225).
     */
    public static List<BookSection> sections(RegistryAccess registries, Locale locale) {
        return sections(registries.registryOrThrow(Material.REGISTRY).entrySet().stream()
                .sorted(Comparator.comparing(entry -> entry.getKey().location().getPath()))
                .map((Map.Entry<ResourceKey<Material>, Material> entry) ->
                        Map.entry(entry.getKey().location(), entry.getValue()))
                .toList(),
                MaterialStage.Lookup.of(registries.registryOrThrow(Material.REGISTRY),
                        registries.registryOrThrow(AlloyRecipe.REGISTRY)),
                BookMaterialOrder.byName(Language.getInstance()::getOrDefault, locale));
    }

    /**
     * The registry-free half of {@link #sections(RegistryAccess)}: everything but the material list
     * comes from the structure JSONs and the code registries, so handing the materials in keeps the
     * whole page tree unit-testable ({@code BookListingTest}) without standing up a datapack
     * registry.
     *
     * @param materials every material to give a page (less those of a switched-off
     *                  {@link MaterialFamily}), in the order the id sort left them; the
     *                  chapter's own order is {@link BookMaterialOrder}'s, applied here
     */
    public static List<BookSection> sections(List<Map.Entry<ResourceLocation, Material>> materials) {
        return sections(materials, MaterialStage.Lookup.EMPTY);
    }

    /**
     * As {@link #sections(List)}, with the stage lookup the materials chapter's ladder needs
     * (issue #1104). {@link MaterialStage.Lookup#EMPTY} derives every stage from the material's
     * own harvest rung alone, which is all a caller with no alloy registry can know.
     */
    public static List<BookSection> sections(List<Map.Entry<ResourceLocation, Material>> materials,
            MaterialStage.Lookup stages) {
        return sections(materials, stages,
                BookMaterialOrder.byName(Language.getInstance()::getOrDefault, Locale.ROOT));
    }

    /**
     * As {@link #sections(List, MaterialStage.Lookup)}, with the order of the chapter's A to Z
     * index handed in (issue #1225), so a test can sort by the shipped English names without a
     * loaded client language.
     */
    public static List<BookSection> sections(List<Map.Entry<ResourceLocation, Material>> all,
            MaterialStage.Lookup stages, Comparator<Map.Entry<ResourceLocation, Material>> byName) {
        // Issue #1336: a material whose group is off has no page, no grid cell and no trait row. A
        // bookmark on it opens the cover, like one on a material a pack removed.
        List<Map.Entry<ResourceLocation, Material>> materials =
                all.stream().filter(entry -> MaterialFamily.materialEnabled(entry.getKey())).toList();
        List<BookMaterialOrder.Stage> ladder = BookMaterialOrder.byStage(materials, stages);
        List<BookTraits.Family> traits = BookTraits.families(materials);
        List<BookSection> sections = new ArrayList<>();
        for (SectionDef def : BookStructure.load().sections()) {
            String titleKey = "book.forgeweave.section." + def.name();
            List<BookPage> authored = new ArrayList<>();
            for (PageDef page : def.pages()) {
                if (page.shown().now()) {
                    authored.add(pageOf(def.name(), page));
                }
            }
            // The generated halves, hooked by section name exactly as upstream hooks its
            // SectionTransformers ("tools"/"materials"/"modifiers", TinkerBook:37-40).
            List<BookPage> pages = switch (def.name()) {
                case "tools" -> withListing(titleKey, authored);
                case "materials" -> withMaterials(authored, ladder, traits, byName);
                case "modifiers" -> {
                    ForgeweaveModifiers.ids().stream()
                            .sorted(Comparator.comparing(ResourceLocation::getPath))
                            .forEach(id -> authored.add(new ModifierPage(id)));
                    yield withListing(titleKey, authored);
                }
                default -> authored;
            };
            sections.add(new BookSection(titleKey, iconOf(def.iconItem()), List.copyOf(pages)));
        }
        sections.add(0, indexSection(sections));
        return List.copyOf(sections);
    }

    /** One authored page def becomes a page; the tool kind reads the registry, text reads lang. */
    private static BookPage pageOf(String sectionName, PageDef def) {
        if (def.type().equals("tool")) {
            ResourceLocation id = ResourceLocation.parse(def.item());
            return new ToolPage(BuiltInRegistries.ITEM.get(id));
        }
        if (def.type().equals("structure")) {
            return new BookPage.StructurePage(def.name(), StructureInfo.load(def.data()));
        }
        String base = "book.forgeweave." + sectionName + "." + def.name();
        return new TextPage(base + ".title", base + ".text", imageOf(def.image()),
                def.data() == null ? null : MiningLadder.load(def.data()),
                def.items().stream().map(ResourceLocation::parse).toList());
    }

    @Nullable
    private static ResourceLocation imageOf(@Nullable String image) {
        if (image == null) {
            return null;
        }
        ResourceLocation id = ResourceLocation.parse(image);
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath());
    }

    private static Supplier<ItemStack> iconOf(String itemId) {
        ResourceLocation id = ResourceLocation.parse(itemId);
        return () -> new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    /**
     * Upstream {@code BookTransformer.IndexTranformer}: the index becomes the first section, named
     * {@code index}, its pages named {@code page1}, {@code page2}, ... -- one
     * {@code ContentSectionList} of up to nine section buttons per page, every section but the
     * index itself getting a button that jumps to its first page. The buttons' targets are
     * book-global page indices (the index section starts at page 0, so the screen's
     * section-relative arithmetic still holds). The traits reference gets a button too, right behind
     * the chapter it sits in, since players did not find it there (issue #1592). Public for {@code BookIndexPagesTest}, which feeds it
     * more sections than the shipped book has.
     */
    public static BookSection indexSection(List<BookSection> others) {
        int buttons = others.size() + (int) others.stream().filter(section -> traitsPage(section) >= 0).count();
        int indexPages = Math.max(1,
                (buttons + BookLayout.INDEX_PAGE_SECTIONS - 1) / BookLayout.INDEX_PAGE_SECTIONS);
        List<BookLink> links = new ArrayList<>();
        int firstPage = indexPages;
        for (BookSection target : others) {
            links.add(new BookLink(target.titleKey(), null, target.icon(), firstPage));
            int traits = traitsPage(target);
            if (traits >= 0) {
                links.add(new BookLink(TRAITS_TITLE, null, () -> new ItemStack(Items.ENCHANTED_BOOK), firstPage + traits));
            }
            firstPage += target.pages().size();
        }
        List<BookPage> pages = new ArrayList<>();
        for (int page = 0; page < indexPages; page++) {
            int first = page * BookLayout.INDEX_PAGE_SECTIONS;
            pages.add(new SectionListPage("page" + (page + 1), List.copyOf(
                    links.subList(first, Math.min(first + BookLayout.INDEX_PAGE_SECTIONS, links.size())))));
        }
        return new BookSection("book.forgeweave.section.index", () -> ItemStack.EMPTY, List.copyOf(pages));
    }

    /** Where the traits reference's listing sits in {@code section}, or -1. */
    private static int traitsPage(BookSection section) {
        for (int page = 0; page < section.pages().size(); page++) {
            if (section.pages().get(page) instanceof ListingPage listing && listing.titleKey().equals(TRAITS_TITLE)) {
                return page;
            }
        }
        return -1;
    }

    /**
     * The materials chapter, stage by stage (issue #1104). Upstream
     * {@code AbstractMaterialSectionTransformer#transform} opens the chapter with
     * {@code ContentPageIconList} grids of one linked item icon per material (issue #479); 1.20
     * splits the chapter into tier-scoped sections that each get their own grid. This keeps one
     * section and gives each stage its own grid inside it:
     *
     * <ol>
     *   <li>the chapter's opening page: one row per stage, with the sentence saying what unlocks
     *       it, jumping to that stage's grid, and a last row for the traits reference. Its
     *       first row opens the A to Z index;
     *   <li>the A to Z index (issue #1225): one more icon grid, holding every material of every
     *       stage sorted by name, for a player who knows a material's name but not its stage;
     *   <li>the authored intro pages;
     *   <li>per stage, in ladder order: the stage's icon grid, then its material pages in
     *       {@link BookMaterialOrder}'s order;
     *   <li>the traits reference: its own listing page, then one page per trait family;
     *   <li>every material page again, sorted by name (issue #1592). The A to Z index opens these, so
     *       turning the page from there leads to the next name, while a stage's pages stay in stage order.
     * </ol>
     *
     * <p>A link is section-relative, so the page indices are counted as the list is built -- the
     * same arithmetic the old single grid did, once per stage.
     *
     * <p>The traits reference sits at the back of this chapter rather than in a section of its own
     * because the chapter list is the tutorial order (issue #1105). It is the same material data
     * read the other way round, so this is where it belongs anyway. The book's index has a button for it.
     */
    private static List<BookPage> withMaterials(List<BookPage> authored,
            List<BookMaterialOrder.Stage> ladder, List<BookTraits.Family> families,
            Comparator<Map.Entry<ResourceLocation, Material>> byName) {
        // Page 0 is the stage listing and page 1 the A to Z index; the authored pages follow, then
        // one grid plus its material pages per stage, then the traits reference.
        int azPage = 1;
        int firstStagePage = azPage + 1 + authored.size();
        List<BookLink> stageRows = new ArrayList<>();
        stageRows.add(new BookLink(MATERIALS_AZ_TITLE, null, null, azPage, MATERIALS_AZ_INDEX_TEXT));
        Map<ResourceLocation, BookLink> materialLinks = new HashMap<>();
        Map<ResourceLocation, MaterialPage> pageOf = new HashMap<>();
        List<BookPage> stagePages = new ArrayList<>();
        for (BookMaterialOrder.Stage stage : ladder) {
            int gridPage = firstStagePage + stagePages.size();
            stageRows.add(new BookLink(stage.stage().nameKey(), null, null, gridPage,
                    stage.stage().unlockKey()));
            List<BookLink> grid = new ArrayList<>();
            List<BookPage> materialPages = new ArrayList<>();
            for (Map.Entry<ResourceLocation, Material> entry : stage.materials()) {
                ResourceLocation id = entry.getKey();
                Material material = entry.getValue();
                BookLink link = new BookLink(BookMaterialOrder.nameKey(id), material.color(),
                        () -> representativeItem(material), gridPage + 1 + materialPages.size());
                grid.add(link);
                materialLinks.put(id, link);
                MaterialPage page = new MaterialPage(id, material, stage.stage());
                pageOf.put(id, page);
                materialPages.add(page);
            }
            stagePages.add(new IconGridPage(stage.stage().nameKey(), List.copyOf(grid)));
            stagePages.addAll(materialPages);
        }

        // One page per family rather than one long roster page, so a trait name on a material page
        // jumps to that trait and nothing else. Its listing page leads, the way every other
        // generated listing in this book does (upstream's ContentListing shape).
        int traitsIndexPage = firstStagePage + stagePages.size();
        stageRows.add(new BookLink(TRAITS_TITLE, null, null, traitsIndexPage, TRAITS_INDEX_TEXT));
        List<BookLink> traitRows = new ArrayList<>();
        List<BookPage> traitPages = new ArrayList<>();
        for (BookTraits.Family family : families) {
            traitRows.add(new BookLink(family.nameKey(), traitsIndexPage + 1 + traitPages.size()));
            traitPages.add(new BookPage.TraitPage(family));
        }

        // Each A to Z icon is the stage icon with another target: the copy of that material's page in
        // the run by name.
        int firstByName = traitsIndexPage + 1 + traitPages.size();
        List<BookLink> azGrid = new ArrayList<>();
        List<BookPage> byNamePages = new ArrayList<>();
        ladder.stream().flatMap(stage -> stage.materials().stream()).sorted(byName).forEach(entry -> {
            BookLink link = materialLinks.get(entry.getKey());
            azGrid.add(new BookLink(link.labelKey(), link.color(), link.icon(), firstByName + byNamePages.size()));
            byNamePages.add(new BookPage.MaterialByNamePage(pageOf.get(entry.getKey())));
        });

        List<BookPage> pages = new ArrayList<>();
        pages.add(new ListingPage(MATERIAL_STAGES_TITLE, List.copyOf(stageRows)));
        pages.add(new IconGridPage(MATERIALS_AZ_TITLE, List.copyOf(azGrid)));
        pages.addAll(authored);
        pages.addAll(stagePages);
        pages.add(new ListingPage(TRAITS_TITLE, List.copyOf(traitRows)));
        pages.addAll(traitPages);
        pages.addAll(byNamePages);
        return List.copyOf(pages);
    }

    /**
     * Upstream {@code ContentListingSectionTransformer#transform}: a generated section opens with a
     * listing page of one linked row per page, titled with the section name, and every content page
     * shifts one along behind it (issue #479). Upstream skips a page whose title is literally
     * {@code "hidden"}; Forgeweave has no hidden pages, so every page gets a row.
     *
     * <p>Deviation from upstream's {@code ModifierSectionTransformer}, which overrides
     * {@code processPage} to drop everything that is not a {@code ContentModifier}: upstream's
     * modifiers section is nothing *but* modifier pages, so the override changes nothing there,
     * while Forgeweave's opens with a written introduction that is worth linking.
     */
    private static List<BookPage> withListing(String titleKey, List<BookPage> content) {
        List<BookLink> links = new ArrayList<>();
        for (int i = 0; i < content.size(); i++) {
            links.add(new BookLink(rowLabelKey(content.get(i)), 1 + i));
        }
        List<BookPage> pages = new ArrayList<>();
        pages.add(new ListingPage(titleKey, List.copyOf(links)));
        pages.addAll(content);
        return List.copyOf(pages);
    }

    /**
     * The lang key a listing row shows for one page -- upstream's {@code page.getTitle()}, except
     * for the page kinds whose title is not authored text: a tool row is the tool's own name
     * ({@code ToolSectionTransformer#processPage}) and a modifier row the modifier's
     * ({@code ModifierSectionTransformer#processPage}), so the listing can never disagree with the
     * page it opens.
     */
    private static String rowLabelKey(BookPage page) {
        return switch (page) {
            case TextPage text -> text.titleKey();
            case ToolPage tool -> tool.tool().getDescriptionId();
            case ModifierPage modifier ->
                    "modifier." + modifier.id().getNamespace() + "." + modifier.id().getPath() + ".name";
            case MaterialPage material -> BookMaterialOrder.nameKey(material.id());
            case BookPage.MaterialByNamePage copy -> BookMaterialOrder.nameKey(copy.page().id());
            case BookPage.TraitPage trait -> trait.family().nameKey();
            case ListingPage listing -> listing.titleKey();
            case IconGridPage listing -> listing.titleKey();
            case SectionListPage sectionList -> sectionList.name(); // never listed; exhaustiveness
            case BookPage.StructurePage structure -> structure.name(); // never listed; exhaustiveness
        };
    }

    /**
     * The item a material's grid icon shows -- upstream's {@code Material#getRepresentativeItem()},
     * which is the item the material is repaired and built with. Forgeweave has no separate
     * representative field, so the repair ingredient stands in for it; an ingredient with no items
     * (a tag no pack fills) falls back to the blank pattern rather than rendering nothing.
     */
    private static ItemStack representativeItem(Material material) {
        ItemStack[] items = material.repairItem().getItems();
        return items.length > 0 ? items[0] : new ItemStack(ForgeweaveItems.PATTERN_BLANK.get());
    }

    /**
     * Every fixed lang key the book structure references -- the cover, the section titles, and each
     * authored page's title/text pair, derived from the structure JSONs so a page added there
     * without its lang lines fails {@code BookLangCoverageTest}. (The generated index section's
     * title key is a bookmark identifier, never rendered, so it is not in the manifest.)
     */
    public static List<String> staticLangKeys() {
        List<String> keys = new ArrayList<>(List.of(
                TITLE, SUBTITLE,
                // Issue #651: the tool/modifier pages' bullet-list headers (upstream's
                // tool.properties / modifier.effect book strings).
                ModifyPageContent.TOOL_PROPERTIES_TITLE,
                ModifyPageContent.MODIFIER_EFFECTS_TITLE,
                // Issue #1104: the materials chapter's ladder page and the per-material-page lines
                // that say which stage it sits in and how it is made.
                MATERIAL_STAGES_TITLE,
                TRAITS_TITLE,
                TRAITS_INDEX_TEXT,
                // Issue #1225: the A to Z index and its row on the ladder page.
                MATERIALS_AZ_TITLE,
                MATERIALS_AZ_INDEX_TEXT,
                MaterialPageContent.STAGE_LINE,
                MaterialPageContent.MADE_BY_MELTING,
                MaterialPageContent.MADE_BY_ALLOYING,
                MaterialPageContent.ALLOY_INPUT,
                MaterialPageContent.TRAIT_GRANTED_BY,
                MaterialPageContent.TRAIT_LEVEL,
                BookTraits.WORKS_ON_TOOLS,
                BookTraits.WORKS_ON_ARMOR,
                BookTraits.WORKS_ON_BOTH));
        for (MaterialStage stage : MaterialStage.values()) {
            keys.add(stage.nameKey());
            keys.add(stage.unlockKey());
        }
        keys.add(MaterialStage.UNLOCK_NO_TRACK_B);
        for (SectionDef def : BookStructure.load().sections()) {
            keys.add("book.forgeweave.section." + def.name());
            for (PageDef page : def.pages()) {
                // Tool pages take their keys from the item; a structure page has no title or text
                // (upstream's multiblock.json carries neither).
                if (!page.type().equals("tool") && !page.type().equals("structure")) {
                    String base = "book.forgeweave." + def.name() + "." + page.name();
                    keys.add(base + ".title");
                    keys.add(base + ".text");
                }
            }
        }
        return List.copyOf(keys);
    }
}
