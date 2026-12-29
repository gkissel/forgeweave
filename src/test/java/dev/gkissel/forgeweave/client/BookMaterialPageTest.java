package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.TestRegistries;
import dev.gkissel.forgeweave.TestTags;
import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.book.BookGeometry;
import dev.gkissel.forgeweave.client.book.MaterialPageContent;
import dev.gkissel.forgeweave.client.book.MaterialPageContent.Icon;
import dev.gkissel.forgeweave.client.book.MaterialPageContent.StatGroup;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.ShippedMaterials;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trait.TraitSides;

/**
 * Parity audit T48 part 2 (issue #633): upstream's material page is a display bar of the stations
 * and demo tools that use the material next to one block per stat type -- the stat type's name
 * underlined beside the parts that read it, its stat lines and its traits, everything hover-explained
 * -- closed by an italic flavour quote. Forgeweave's drew a title and a flat run of stat lines
 * followed by bare trait names.
 *
 * <p>Upstream {@code library/book/content/ContentMaterial#build}, {@code #addStatsDisplay},
 * {@code #addDisplayItems} and {@code #getTraitLines} (1.12 clone, pinned commit in NOTICE.md).
 * Everything asserted here is the page's content rather than its pixels, so it needs no client:
 * {@link MaterialPageContent} is the seam {@code BookScreen} measures and draws from.
 */
class BookMaterialPageTest {

    private static RegistryOps<JsonElement> ops;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ops = TestRegistries.ops(JsonOps.INSTANCE);
    }

    private static Material shipped(String name) {
        return parse(name, false);
    }

    /** {@code name} as an addon could write it, with a tool head and nothing for armor. */
    private static Material toolOnly(String name) {
        return parse(name, true);
    }

    private static Material parse(String name, boolean toolOnly) {
        String path = "/data/forgeweave/forgeweave/material/" + name + ".json";
        try (InputStream in = BookMaterialPageTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing shipped material JSON: " + path);
            JsonElement json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return Material.CODEC.parse(ops, toolOnly ? ShippedMaterials.withoutArmor(json.getAsJsonObject()) : json).getOrThrow();
        } catch (Exception e) {
            throw new AssertionError("could not read " + path, e);
        }
    }

    private static Identifier fw(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static Component hoverOf(Component line) {
        HoverEvent hover = line.getStyle().getHoverEvent();
        assertNotNull(hover, "no hover event on \"" + line.getString() + "\"");
        Component text = hover instanceof HoverEvent.ShowText(Component shown) ? shown : null;
        assertNotNull(text, "hover event on \"" + line.getString() + "\" is not SHOW_TEXT");
        return text;
    }

    @Test
    void statGroupsFollowUpstreamsBlockOrderAndSkipTheBlocksAMaterialLacks() {
        List<StatGroup> wood = MaterialPageContent.statGroups(shipped("wood"));

        assertEquals(List.of(PartItem.Kind.HEAD, PartItem.Kind.HANDLE, PartItem.Kind.EXTRA, PartItem.Kind.BOW,
                        PartItem.Kind.SHAFT, PartItem.Kind.PLATING),
                wood.stream().map(StatGroup::kind).toList(),
                "upstream addStatsDisplay runs HEAD, HANDLE then EXTRA; the ranged blocks follow while "
                        + "Forgeweave folds them into the material page (#626 adds wood's SHAFT)");
        assertEquals(List.of("tooltip.forgeweave.stat_type.head", "tooltip.forgeweave.stat_type.handle",
                        "tooltip.forgeweave.stat_type.extra", "tooltip.forgeweave.stat_type.bow",
                        "tooltip.forgeweave.stat_type.shaft", MaterialPageContent.ARMOR_TRAITS),
                wood.stream().map(StatGroup::nameKey).toList(),
                "the block heading is the stat type's own name, the key the part tooltips already use");

        List<StatGroup> string = MaterialPageContent.statGroups(shipped("string"));
        assertEquals(List.of(PartItem.Kind.BOWSTRING), string.stream().map(StatGroup::kind).toList(),
                "a bowstring-only material gets exactly one block -- upstream returns early on a null stat");
    }

    /** Issue #1599: readers missed the bow block, so it alone stands apart from the block above it. */
    @Test
    void onlyTheBowBlockHasAGapAboveIt() {
        for (String material : List.of("wood", "iron", "bone", "string")) {
            for (StatGroup group : MaterialPageContent.statGroups(shipped(material))) {
                assertEquals(group.kind() == PartItem.Kind.BOW ? MaterialPageContent.BOW_GAP : 0,
                        MaterialPageContent.gapAbove(group), material + " " + group.nameKey());
            }
        }
    }

    /**
     * Armor closes the page with its traits, under what the material gives as maille and as a large plate
     * (issue #1481), and with what each plating piece gives (issue #1597).
     */
    @Test
    void aMaterialThatMakesArmorShowsTheTraitsItGivesIt() {
        StatGroup cobalt = MaterialPageContent.statGroups(shipped("cobalt")).getLast();
        assertEquals(MaterialPageContent.ARMOR_TRAITS, cobalt.nameKey());
        assertEquals(PartItem.Kind.PLATING, cobalt.kind(), "the icon cycles through the plating");
        assertEquals(List.of(fw("melee_protection")), cobalt.traits().stream().map(MaterialPageContent.TraitLine::id).toList());
        assertEquals(List.of("gui.forgeweave.stat.toughness", "gui.forgeweave.stat.knockback_resistance",
                "gui.forgeweave.stat.extra_armor"), cobalt.stats().stream().map(BookMaterialPageTest::key).toList());

        StatGroup vine = MaterialPageContent.statGroups(shipped("vine")).getLast();
        assertEquals(PartItem.Kind.MAILLE, vine.kind(), "vine makes maille and no plating");
        assertEquals(List.of("gui.forgeweave.stat.toughness", "gui.forgeweave.stat.knockback_resistance"),
                vine.stats().stream().map(BookMaterialPageTest::key).toList());
        StatGroup paper = MaterialPageContent.statGroups(shipped("paper")).getLast();
        assertEquals(PartItem.Kind.PLATING, paper.kind(), "paper makes plating and no maille");
        assertEquals(List.of("gui.forgeweave.stat.extra_armor"), paper.stats().stream().map(BookMaterialPageTest::key).toList());
        assertTrue(MaterialPageContent.statGroups(toolOnly("stone")).stream()
                .noneMatch(group -> group.nameKey().equals(MaterialPageContent.ARMOR_TRAITS)), "stone makes no armor");
    }

    /** Issue #1597: helmet to boots, each with the lines the piece's own tooltip has. */
    @Test
    void theArmorBlockShowsWhatEachPlatingPieceGives() {
        Material iron = shipped("iron");
        List<MaterialPageContent.PlatingPiece> pieces = MaterialPageContent.statGroups(iron).getLast().plating();

        assertEquals(List.of("plating_helmet", "plating_chestplate", "plating_leggings", "plating_boots"),
                pieces.stream().map(piece -> BuiltInRegistries.ITEM.getKey(piece.part().getItem()).getPath()).toList());
        for (int i = 0; i < pieces.size(); i++) {
            assertEquals(StationText.armorPartStats(ToolConstants.ARMOR.get(i), ToolConstants.Role.PLATING, iron),
                    pieces.get(i).stats());
            assertEquals(List.of("gui.forgeweave.stat.durability", "gui.forgeweave.stat.armor"),
                    pieces.get(i).stats().stream().limit(2).map(BookMaterialPageTest::key).toList());
        }
        for (Material material : List.of(shipped("vine"), toolOnly("stone"))) {
            assertEquals(List.of(), MaterialPageContent.statGroups(material).getLast().plating(), "makes no plating");
        }
    }

    /**
     * Issue #1481: an addon's material with no plating and no maille still makes heavy armor's large plate. Its
     * block shows the fixed bonus, the traits that work there and a note for each that does not.
     */
    @Test
    void aToolMaterialShowsWhatItsLargePlateGivesHeavyArmor() {
        for (String material : List.of("wood", "stone", "flint", "slime")) {
            StatGroup plate = MaterialPageContent.statGroups(toolOnly(material)).getLast();
            assertEquals(MaterialPageContent.LARGE_PLATE, plate.nameKey(), material);
            assertEquals("gui.forgeweave.armor_part.large_plate", key(plate.stats().getFirst()), material);
            assertEquals("gui.forgeweave.stat.extra_armor", key(plate.stats().get(1)), material);
            List<Identifier> granted = toolOnly(material).traits().forPart(PartItem.Kind.PLATING);
            assertEquals(granted.stream().filter(id -> !TraitSides.idleOnArmor(id)).toList(),
                    plate.traits().stream().map(MaterialPageContent.TraitLine::id).toList(), material);
            assertEquals(granted.stream().filter(TraitSides::idleOnArmor).count(),
                    plate.stats().stream().filter(line -> key(line).equals("gui.forgeweave.trait.idle_on_armor")).count(),
                    material);
            assertTrue(MaterialPageContent.partsFor(plate, fw(material)).getFirst()
                    .is(ForgeweaveItems.PART_LARGE_PLATE.get()), material + " shows the large plate");
        }
        assertTrue(MaterialPageContent.statGroups(shipped("cobalt")).stream()
                .noneMatch(group -> group.nameKey().equals(MaterialPageContent.LARGE_PLATE)),
                "cobalt has the armor block, which holds for its large plate too");
    }

    private static String key(Component line) {
        return ((TranslatableContents) line.getContents()).getKey();
    }

    @Test
    void everyStatLineExplainsItselfOnHover() {
        for (StatGroup group : MaterialPageContent.statGroups(shipped("wood"))) {
            assertFalse(group.stats().isEmpty(), group.nameKey() + " contributed a block with no stat lines");
            for (Component stat : group.stats()) {
                if (key(stat).equals("gui.forgeweave.trait.idle_on_armor")) {
                    continue; // the note is the whole explanation
                }
                assertNotNull(hoverOf(stat));
            }
        }
    }

    @Test
    void traitLinesRepeatUnderEveryBlockInUpstreamsBookStyling() {
        Material prismarine = shipped("prismarine");
        // The large plate block leaves out traits that do nothing on armor; it has a test of its own.
        List<StatGroup> groups = MaterialPageContent.statGroups(prismarine).stream()
                .filter(group -> !group.nameKey().equals(MaterialPageContent.LARGE_PLATE)).toList();

        for (StatGroup group : groups) {
            assertEquals(prismarine.traits().forPart(group.kind()).size(), group.traits().size(),
                    "upstream getAllTraitsForStats falls back to the general list, so every block "
                            + "lists the traits a part of its kind grants");
            for (MaterialPageContent.TraitLine entry : group.traits()) {
                Component trait = entry.line();
                assertEquals(TextColor.DARK_GRAY.getValue(),
                        trait.getStyle().getColor() == null ? null : trait.getStyle().getColor().getValue(),
                        "upstream getTraitLines colours a book trait line DARK_GRAY");
                assertTrue(trait.getStyle().isUnderlined(), "upstream getTraitLines underlines it");
                assertEquals(prismarine.color(), hoverOf(trait).getStyle().getColor(),
                        "upstream prefixes the hover description with the material's text colour");
                // Issue #1104: the line carries the id it came from, which is what lets the page
                // link it to the trait's reference entry.
                assertTrue(prismarine.traits().forPart(group.kind()).contains(entry.id()),
                        "a trait line must name the id it was built from");
            }
        }
        assertTrue(groups.stream().anyMatch(group -> !group.traits().isEmpty()),
                "prismarine grants traits; a page with none would prove nothing here");
    }

    @Test
    void everyStatBlockNamesTheRegisteredPartsThatReadIt() {
        List<ItemStack> heads = MaterialPageContent.partsFor(PartItem.Kind.HEAD, fw("wood"));

        assertFalse(heads.isEmpty(), "upstream shows the tool parts that have a use for the stat");
        assertTrue(heads.stream().anyMatch(stack -> stack.is(ForgeweaveItems.PART_PICKAXE_HEAD.get())),
                "a pickaxe head reads the HEAD block");
        assertTrue(heads.stream().noneMatch(stack -> stack.is(ForgeweaveItems.PART_TOOL_HANDLE.get())),
                "a tool handle does not");
    }

    @Test
    void theDisplayBarLeadsWithTheRepresentativeItemAndTheStationsThatMakeIt() {
        // 26.x: an empty tag lists no items (1.21.1 listed a barrier), so wood's #minecraft:planks
        // repair item needs a plank in it to have a representative item at all.
        List<Icon> wood;
        TestTags.bindItemTags(Map.of(ItemTags.PLANKS, List.of(BuiltInRegistries.ITEM.wrapAsHolder(Items.OAK_PLANKS))));
        try {
            wood = MaterialPageContent.craftIcons(fw("wood"), shipped("wood"));
        } finally {
            TestTags.bindItemTags(Map.of());
        }

        assertTrue(wood.size() >= 2, "upstream leads with the representative item, then the Part Builder");
        assertEquals(null, wood.get(0).tooltip(),
                "the representative item keeps its own name as hover text (ElementItem's default)");
        assertTrue(wood.get(1).stack().is(ForgeweaveItems.PART_BUILDER.get()),
                "wood is craftable, so upstream's material.craft_partbuilder icon follows it");
        assertEquals("book.forgeweave.material.craft_partbuilder",
                ((TranslatableContents) wood.get(1).tooltip().getContents()).getKey());
        assertTrue(wood.stream().noneMatch(icon -> icon.stack().is(ForgeweaveItems.CASTING_BASIN.get())),
                "wood has no molten fluid, so it is not castable and gets no basin icon");

        List<Icon> iron = MaterialPageContent.craftIcons(fw("iron"), shipped("iron"));
        assertTrue(iron.stream().anyMatch(icon -> icon.stack().is(ForgeweaveItems.CASTING_BASIN.get())),
                "iron melts to forgeweave:molten_iron, which is what upstream's isCastable() stands for");
    }

    @Test
    void theDemoToolsAreUpstreamsBarFilteredToWhatTheMaterialCanBuild() {
        List<ToolAssemblyRecipes.Entry> wood =
                MaterialPageContent.demoTools(shipped("wood"), MaterialPageContent.DISPLAY_ITEMS);

        assertFalse(wood.isEmpty(), "wood carries head, handle and extra stats, so it builds the whole bar");
        assertEquals(List.of(ForgeweaveItems.TOOL_PICKAXE.get(), ForgeweaveItems.TOOL_MATTOCK.get(),
                        ForgeweaveItems.TOOL_BROADSWORD.get(), ForgeweaveItems.TOOL_HAMMER.get(),
                        ForgeweaveItems.TOOL_CLEAVER.get(), ForgeweaveItems.TOOL_SHURIKEN.get(),
                        ForgeweaveItems.TOOL_FRYING_PAN.get(), ForgeweaveItems.TOOL_LUMBERAXE.get(),
                        ForgeweaveItems.TOOL_BATTLESIGN.get()),
                wood.stream().map(entry -> (Object) entry.tool().get()).toList(),
                "upstream's bar is pickaxe, mattock, broadSword, hammer, cleaver, shuriken, fryPan, "
                        + "lumberAxe, battleSign, in that order");
        assertTrue(wood.size() <= MaterialPageContent.DISPLAY_ITEMS,
                "upstream stops the column at nine items");

        assertEquals(List.of(), MaterialPageContent.demoTools(shipped("string"), MaterialPageContent.DISPLAY_ITEMS),
                "a bowstring-only material builds none of the bar's tools -- upstream's hasValidMaterials");
        assertEquals(2, MaterialPageContent.demoTools(shipped("wood"), 2).size(), "the cap is honoured");
    }

    @Test
    void theFlavourQuoteIsKeyedOnTheMaterial() {
        assertEquals("material.forgeweave.wood.flavour", MaterialPageContent.flavourKey(fw("wood")),
                "upstream reads <material>.flavour out of the book's own language file");
    }

    /** The end rod's own color is almost the paper's. A title darkens until it reads and no further. */
    @Test
    void everyMaterialTitleReadsOnThePaper() throws IOException {
        for (Holder.Reference<Material> material
                : ShippedMaterials.registries().lookupOrThrow(Material.REGISTRY).listElements().toList()) {
            int color = material.value().color().getValue();
            int title = BookGeometry.titleColor(color);
            double before = BookGeometry.contrast(color, BookGeometry.PAPER_COLOR);
            double after = BookGeometry.contrast(title, BookGeometry.PAPER_COLOR);
            String name = material.key().identifier().getPath();
            if (before >= BookGeometry.TITLE_CONTRAST) {
                assertEquals(color, title, name + " reads already and must keep its color");
            } else {
                assertTrue(after >= BookGeometry.TITLE_CONTRAST && after < BookGeometry.TITLE_CONTRAST + 0.15,
                        name + " has a contrast of " + after);
            }
        }
        assertEquals(0x88967E, BookGeometry.titleColor(shipped("endrod").color().getValue()));
    }
}
