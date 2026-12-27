package dev.gkissel.forgeweave.client.book;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialStage;

/**
 * One page of the guide book -- the Forgeweave equivalents of the page types the 1.12 book's
 * shipped sections actually use ({@code sections/*.json} "type" values in
 * {@code resources/assets/tconstruct/book/}: {@code text}, {@code "image with text below"},
 * {@code tool}, {@code modifier}, {@code structure}, plus the material stat pages its
 * {@code MaterialSectionTransformer} generates). Upstream renders these through Mantle's book
 * engine; Forgeweave's {@link BookScreen} renders them directly, and the registry-driven kinds
 * ({@link ToolPage}, {@link MaterialPage}, {@link ModifierPage}) pull live data instead of static
 * JSON so the book can never drift from what is actually registered.
 *
 */
public sealed interface BookPage {

    /**
     * A titled page of wrapped body text, optionally with an image between title and text (the
     * 1.12 {@code text} and {@code "image with text below"} page types folded together -- the only
     * difference between them is whether {@code image} is present). A page whose JSON names a
     * {@code data} file draws that {@link MiningLadder} under its text, and one naming
     * {@code items} draws those items as a row of icons under its title.
     */
    record TextPage(String titleKey, String textKey, @Nullable ResourceLocation image,
            @Nullable MiningLadder ladder, List<ResourceLocation> items) implements BookPage {
        public TextPage(String titleKey, String textKey) {
            this(titleKey, textKey, null, null, List.of());
        }
    }

    /**
     * A tool's page, upstream's {@code ContentTool} (issue #651): name, Tool Station blurb, the
     * "Properties:" bullets, and the modify-station diagram of the tool with its parts.
     */
    record ToolPage(Item tool) implements BookPage {}

    /**
     * A material's stat page, rendered live from the datapack {@link Material} registry. The stage
     * is the chapter's ladder rung (issue #1104): shown on the page, and the reason the page sits
     * where it does.
     */
    record MaterialPage(ResourceLocation id, Material material, MaterialStage stage) implements BookPage {}

    /**
     * The same page again, in the run behind the A to Z grid (issue #1592): there the next page is the
     * next material by name. Every other link opens the stage's {@link MaterialPage}.
     */
    record MaterialByNamePage(MaterialPage page) implements BookPage {}

    /**
     * One trait family's reference entry (issue #1104): its levels, what each level does, and the
     * materials that grant it. Built from {@link BookTraits}, i.e. from whatever traits the loaded
     * materials actually name, so nothing here is a hardcoded roster.
     */
    record TraitPage(BookTraits.Family family) implements BookPage {}

    /**
     * A modifier's page, upstream's {@code ContentModifier} (issue #651): the coloured name,
     * description, "Effects:" bullets, and the diagram of a demo pickaxe over the reagent slot.
     */
    record ModifierPage(ResourceLocation id) implements BookPage {}

    /**
     * A section's opening navigation page: one linked text row per page of the section, titled with
     * the section name. Upstream's {@code ContentListing}, inserted at index 0 of the tools and
     * modifiers sections by {@code ContentListingSectionTransformer#transform} (issue #479).
     */
    record ListingPage(String titleKey, List<BookLink> links) implements BookPage {}

    /**
     * A section's opening navigation page as a grid of item icons, each linking to a page and
     * naming it on hover. Upstream's {@code ContentPageIconList}, which
     * {@code AbstractMaterialSectionTransformer#transform} puts in front of the materials section
     * instead of a text listing (issue #479).
     */
    record IconGridPage(String titleKey, List<BookLink> links) implements BookPage {}

    /**
     * One page of the generated index section (issue #651): Mantle's {@code ContentSectionList},
     * a 3x3 grid of 42x42 section buttons -- each drawing its section's icon at 32px with the
     * title underneath ({@code ElementSection}) and jumping to the section's first page. Built by
     * {@code BookTransformer.IndexTranformer}, which names the pages {@code page1}, {@code page2},
     * ... one per nine sections; the name is the page's bookmark segment ({@code index.page1}).
     * A link's {@code targetPage} is book-global here, since the index section starts at page 0.
     */
    record SectionListPage(String name, List<BookLink> links) implements BookPage {}

    /**
     * The smeltery section's rotating 3D schematic (issue #651): upstream's {@code structure} page
     * type -- Mantle's {@code ContentStructure} building an {@code ElementStructure} over the
     * block spans of a structure data file, drag to rotate, the refresh arrow toggling the
     * build-up animation. The name is the page's bookmark segment; the shipped page has no title
     * or text, exactly as upstream's {@code smeltery/multiblock.json} carries neither.
     */
    record StructurePage(String name, StructureInfo structure) implements BookPage {}
}
