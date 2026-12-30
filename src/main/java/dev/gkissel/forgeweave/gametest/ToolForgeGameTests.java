package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.StationMenu;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * docs/SCOPE.md M3 issue #152's verification: the Tool Forge is a Tool Station superset with two
 * differences, and both are tested here from the menu a player would actually be looking at.
 *
 * <ul>
 *   <li><b>The large-tool gate</b>, against a real large tool since issue #157: that issue filled
 *       {@code #forgeweave:large_tools} with the five large harvest tools and dropped #152's
 *       synthetic hatchet fixture, so these tests build a hammer -- it comes out of the Tool Forge
 *       and is refused, with a reason, at the Tool Station.
 *   <li><b>The 5% repair discount</b> (a Forgeweave deviation, maintainer decision 2026-08-12).
 *   <li><b>The tab roster</b> (issue #336): a Tool Station's sidebar offers only what it can build,
 *       and its menu refuses a forge-only tab id even when one is sent to it directly.
 * </ul>
 *
 * <p>Assembly of a <em>small</em> tool at the forge is tested too, because "superset" is the actual
 * requirement and a gate that accidentally inverted would still pass the two tests above.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ToolForgeGameTests {

    private static final BlockPos POS = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void largeToolAssemblesAtTheForge(GameTestHelper helper) {
        ItemStack output = loadHammerParts(helper,ForgeweaveBlocks.TOOL_FORGE.get()).getSlot(
                ToolStationMenu.OUTPUT_SLOT).getItem();

        helper.assertTrue(output.is(ForgeweaveItems.TOOL_HAMMER.get()),
                "the Tool Forge must assemble a large tool, got " + output);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void largeToolRejectedAtTheStationWithAReason(GameTestHelper helper) {
        ToolStationMenu menu = loadHammerParts(helper,ForgeweaveBlocks.TOOL_STATION.get());

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "the Tool Station must not assemble a large tool, got "
                        + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem());

        // A silent empty output slot is indistinguishable from "you loaded the wrong parts"; the
        // issue's requirement is a *visible* reason, which is the string the screen puts in its info
        // panel. Asserted on the key rather than the English text so a wording change isn't a failure.
        StationMenu.Rejection rejection = menu.rejection();
        helper.assertTrue(rejection != null, "the Tool Station must say why it refused a large tool");
        helper.assertTrue(rejection.message().getContents()
                        instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().equals("gui.forgeweave.tool_station.needs_forge"),
                "expected the needs_forge message, got " + rejection.message());
        // #378: a refused craft is upstream's error class, so the panel captions it ERROR.
        helper.assertFalse(rejection.warning(), "a large tool the station cannot build is an error, not a warning");
        helper.succeed();
    }

    /** The classification itself, independent of either block: the hammer is large, the pickaxe isn't. */
    @GameTest(template = "empty")
    public static void onlyTaggedToolsAreLarge(GameTestHelper helper) {
        helper.assertTrue(
                ToolAssemblyRecipes.isLargeToolHead(List.of(new ItemStack(ForgeweaveItems.PART_HAMMER_HEAD.get()))),
                "#forgeweave:large_tools holds the hammer (issue #157)");
        helper.assertFalse(
                ToolAssemblyRecipes.isLargeToolHead(List.of(new ItemStack(ForgeweaveItems.PART_PICKAXE_HEAD.get()))),
                "an untagged tool must not be gated");
        helper.succeed();
    }

    /**
     * M3.5 issue #401, JEI catalyst routing for the bow family: {@code jei.AssemblyRecipes#isLarge}
     * is what decides whether a bow's assembly recipe is listed under the Tool Station catalyst
     * ({@code jei.AssemblyCategory#TYPE}) or the Tool Forge one ({@code LARGE_TYPE}), and it answers
     * with {@code #forgeweave:large_tools}. Upstream's own split is
     * {@code TinkerRangedWeapons#registerToolBuilding}: {@code registerToolCrafting(shortBow)} but
     * {@code registerToolForgeCrafting(longBow)} / {@code registerToolForgeCrafting(crossBow)}.
     * {@link #exactlyElevenToolsAreForgeOnly} counts the tag; this names the three bows in it.
     */
    @GameTest(template = "empty")
    public static void theTwoForgeTierBowsAreTaggedLarge(GameTestHelper helper) {
        helper.assertFalse(isLarge(ForgeweaveItems.TOOL_SHORTBOW.get()),
                "the shortbow builds at a Tool Station, so JEI must list it under the station catalyst");
        helper.assertTrue(isLarge(ForgeweaveItems.TOOL_LONGBOW.get()),
                "the longbow is registerToolForgeCrafting upstream, so JEI must list it under the forge catalyst");
        helper.assertTrue(isLarge(ForgeweaveItems.TOOL_CROSSBOW.get()),
                "the crossbow is registerToolForgeCrafting upstream, so JEI must list it under the forge catalyst");
        helper.succeed();
    }

    /** {@code jei.AssemblyRecipes#isLarge}'s own body, which that package-private class cannot expose here. */
    private static boolean isLarge(net.minecraft.world.item.Item tool) {
        return ToolAssemblyRecipes.entryFor(new ItemStack(tool))
                .map(ToolAssemblyRecipes::isLargeTool)
                .orElseThrow(() -> new AssertionError(tool + " has no assembly entry at all"));
    }

    /**
     * The split {@code jei.AssemblyRecipes#isLarge} drives (docs/SCOPE.md M3 issue #165): {@code
     * jei.AssemblyCategory#TYPE} gets what the Tool Station itself builds, {@code LARGE_TYPE} gets
     * only {@code #forgeweave:large_tools}'. Item tags aren't bound outside a running server ({@code
     * jei.JeiRecipesTest}'s own class javadoc), so this is the one place that predicate is checked
     * against the real, datapack-bound tag rather than a plain unit test.
     */
    @GameTest(template = "empty")
    public static void onlyTheForgeTierIsForgeOnly(GameTestHelper helper) {
        // #1066: the built-in half, because this is a count of what Forgeweave itself ships. A tool
        // another mod registers is that mod's roster to keep, and the GameTest addon registers one.
        long large = ToolAssemblyRecipes.BUILT_IN.stream().filter(ToolAssemblyRecipes::isLargeTool).count();

        helper.assertTrue(large == FORGE_ONLY_ENTRIES,
                "#forgeweave:large_tools tags exactly the Tool Forge tier's " + FORGE_ONLY_ENTRIES
                        + " entries, counted " + large);
        helper.assertTrue(ToolAssemblyRecipes.BUILT_IN.size() - large == 22,
                "the Tool Station's own tab row is the other twenty-two (M3.5 #394 added the shortbow, "
                        + "#678 the four light armor pieces, #653 the arrow and #1261 the glaive, the spear and the shield; #395's "
                        + "longbow and crossbow, #448's shuriken and #735's four heavy pieces are forge-only)");
        helper.succeed();
    }

    /**
     * How many {@link ToolAssemblyRecipes#ENTRIES} rows the Tool Forge alone can assemble: issue
     * #152's eleven large tools, #1261's halberd, #1326's trident, plus issue #1006's four heavy armor pieces, which joined {@code
     * #forgeweave:large_tools} when the Armor Station was retired.
     */
    private static final int FORGE_ONLY_ENTRIES = 17;

    /**
     * How many sidebar <em>tabs</em> those entries amount to. Fewer than the entries since issue
     * #1081: the four heavy armor pieces share one Heavy armor button, so the twelve large tools plus
     * that one button are what a Tool Station's column drops.
     */
    private static final int FORGE_ONLY_TABS = FORGE_ONLY_ENTRIES - 3;

    /**
     * Issue #336: the battleaxe is Tool Forge tier too. Upstream 1.12 never shipped it -- its
     * {@code TinkerRegistry.registerToolForgeCrafting(battleAxe)} sits commented out at
     * {@code tools/melee/TinkerMeleeWeapons.java:104} -- but the line it is commented out on is the
     * <em>forge</em> registration, so the shape Forgeweave does ship follows that intent rather than
     * the Tool Station's registry.
     */
    @GameTest(template = "empty")
    public static void battleaxeIsForgeOnly(GameTestHelper helper) {
        helper.assertTrue(loadBattleaxeParts(helper, ForgeweaveBlocks.TOOL_FORGE.get())
                        .getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.TOOL_BATTLEAXE.get()),
                "the Tool Forge must assemble a battleaxe");
        helper.assertTrue(loadBattleaxeParts(helper, ForgeweaveBlocks.TOOL_STATION.get())
                        .getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "the Tool Station must not assemble a battleaxe (issue #336)");
        helper.succeed();
    }

    /**
     * Issue #336's tab list: a Tool Station's sidebar offers the repair tab plus only what it can
     * actually build, the Tool Forge's offers every entry there is. Upstream draws the large-tool
     * line in {@code ContainerToolForge#getBuildableTools}, which overrides the Tool Station's
     * {@code TinkerRegistry.getToolStationCrafting()} with {@code getToolForgeCrafting()} and is
     * what {@code GuiToolStation} builds its button column from.
     *
     * <p>Since issue #1006 retired the Armor Station, armor is in this same list rather than off on
     * a third block: the four light pieces are in the Tool Station's column and the four heavy ones
     * are behind the forge gate with the large tools, which is the only split left.
     */
    @GameTest(template = "empty")
    public static void stationTabsOmitTheForgeTier(GameTestHelper helper) {
        List<Integer> station = ToolStationTabs.visible(false);
        List<Integer> forge = ToolStationTabs.visible(true);

        helper.assertTrue(forge.size() == ToolStationTabs.TABS.size(),
                "the Tool Forge builds the whole roster, got " + forge.size() + " of "
                        + ToolStationTabs.TABS.size());
        helper.assertTrue(station.size() == ToolStationTabs.TABS.size() - FORGE_ONLY_TABS,
                "the Tool Station's sidebar drops the " + FORGE_ONLY_TABS
                        + " forge-only tabs, got " + station.size());
        helper.assertTrue(station.contains(ToolStationTabs.REPAIR), "every station keeps its repair tab");
        for (int index : station) {
            ToolStationTabs.Tab tab = ToolStationTabs.get(index);
            helper.assertFalse(!tab.isRepair() && ToolAssemblyRecipes.isLargeTool(tab.entry()),
                    "a Tool Station tab must not build a forge-only entry, got " + tab.title().getString());
        }
        // #1006: the light set is on the Tool Station's own column, the heavy set is not. #1081:
        // each set is one tab that builds all four, so the question is which tab lists the piece.
        for (ToolConstants.Entry light : List.of(ToolConstants.HELMET, ToolConstants.CHESTPLATE,
                ToolConstants.LEGGINGS, ToolConstants.BOOTS)) {
            helper.assertTrue(station.stream().anyMatch(index -> ToolStationTabs.get(index).entries().stream()
                            .anyMatch(entry -> entry.constants() == light)),
                    "the Tool Station's sidebar must carry " + light.id());
        }
        for (ToolConstants.Entry heavy : ToolConstants.HEAVY_ARMOR) {
            helper.assertFalse(station.stream().anyMatch(index -> ToolStationTabs.get(index).entries().stream()
                            .anyMatch(entry -> entry.constants() == heavy)),
                    "the Tool Station's sidebar must not carry " + heavy.id());
        }
        helper.succeed();
    }

    /**
     * The gate is the menu's, not the sidebar's: a forge-only tab index sent to a Tool Station menu
     * (a hand-built packet, or JEI's [+] transfer) is refused outright rather than merely undrawn.
     */
    @GameTest(template = "empty")
    public static void stationRefusesAForgeOnlyTabButton(GameTestHelper helper) {
        int hammerTab = ToolStationTabs.indexOfTool(ForgeweaveItems.TOOL_HAMMER.get());
        helper.assertTrue(hammerTab >= 0, "the hammer must have a tab at all");

        helper.assertFalse(clickTab(helper, ForgeweaveBlocks.TOOL_STATION.get(), hammerTab),
                "the Tool Station must refuse the hammer's tab (issue #336)");
        helper.assertTrue(clickTab(helper, ForgeweaveBlocks.TOOL_FORGE.get(), hammerTab),
                "the Tool Forge must accept it");
        helper.succeed();
    }

    /** Whether {@code station}'s menu accepts tab button {@code id}. */
    private static boolean clickTab(GameTestHelper helper, Block station, int id) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, station);
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);
        boolean accepted = menu.clickMenuButton(player, id);
        helper.assertTrue(accepted == (menu.getSelectedTab() == id),
                "a refused tab button must leave the selection alone, got " + menu.getSelectedTab());
        return accepted;
    }

    /** Superset: everything the Tool Station assembles, the Tool Forge assembles too. */
    @GameTest(template = "empty")
    public static void forgeAlsoAssemblesSmallTools(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, ForgeweaveBlocks.TOOL_FORGE.get());
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        blockEntity.container().setItem(0, ToolAssembly.part(ForgeweaveItems.PART_PICKAXE_HEAD.get(), "stone"));
        blockEntity.container().setItem(1, ToolAssembly.part(ForgeweaveItems.PART_TOOL_BINDING.get(), "wood"));
        blockEntity.container().setItem(2, ToolAssembly.part(ForgeweaveItems.PART_TOOL_HANDLE.get(), "wood"));

        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);
        menu.broadcastChanges();

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.TOOL_PICKAXE.get()),
                "the Tool Forge must still build the tools a Tool Station builds");
        helper.succeed();
    }

    /**
     * The repair discount, as arithmetic. A stone-headed tool's repair item is worth its head
     * material's head durability -- 120 -- at the Tool Station; at the Tool Forge the same repair
     * costs 5% less material, i.e. one item goes {@code ceil(120 / 0.95) = 127} as far.
     */
    @GameTest(template = "empty")
    public static void forgeRepairItemGoesFivePercentFurther(GameTestHelper helper) {
        int station = ToolAssemblyRecipes.repairIncrement(120, 128, 128, 0, 0, false);
        int forge = ToolAssemblyRecipes.repairIncrement(120, 128, 128, 0, 0, true);

        helper.assertTrue(station == 120, "expected the Tool Station's unchanged 120, got " + station);
        helper.assertTrue(forge == 127, "expected ceil(120 / 0.95) = 127 at the Tool Forge, got " + forge);
        helper.succeed();
    }

    /**
     * The same discount end to end: the Broken pickaxe {@code ToolStationGameTests} repairs to 7
     * damage with one cobblestone at a Tool Station comes back undamaged from a Tool Forge.
     *
     * <p>Both numbers are exact, not "less than": 127 damage, minus 120 (a stone head alone carries
     * only the head-scoped {@code forgeweave:cheapskate}, issue #493, not the general repair-bonus
     * {@code forgeweave:cheap}) = 7 at the station; minus {@code ceil(120 / 0.95) = 127} = 0 (exact)
     * at the forge. Same tool, same single cobblestone, so the only variable is the block.
     */
    @GameTest(template = "empty")
    public static void forgeRepairsFurtherForTheSameMaterial(GameTestHelper helper) {
        helper.assertTrue(repairDamageAfterOneCobblestone(helper, ForgeweaveBlocks.TOOL_STATION.get()) == 7,
                "the Tool Station's repair must be unchanged by #152");
        helper.assertTrue(repairDamageAfterOneCobblestone(helper, ForgeweaveBlocks.TOOL_FORGE.get()) == 0,
                "the Tool Forge's 5% discount must show as a larger repair for the same one item");
        helper.succeed();
    }

    /** Breaks a stone/wood pickaxe outright, then repairs it with one cobblestone at {@code station}. */
    private static int repairDamageAfterOneCobblestone(GameTestHelper helper, Block station) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        // Assembled at a Tool Station regardless of where it is repaired -- a pickaxe is not large,
        // so both blocks build the identical stack and the repair is the only thing under test.
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, POS, "stone", "wood", "wood");
        pickaxe.hurtAndBreak(1_000, helper.getLevel(), player, brokenItem -> {});
        helper.assertTrue(ToolItem.isBroken(pickaxe), "the test needs a Broken tool to repair");

        helper.setBlock(POS, station);
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        blockEntity.container().setItem(0, pickaxe);
        blockEntity.container().setItem(1, new ItemStack(Items.COBBLESTONE, 1));
        blockEntity.container().setItem(2, ItemStack.EMPTY);

        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);
        menu.broadcastChanges();
        ItemStack repaired = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue(repaired.is(ForgeweaveItems.TOOL_PICKAXE.get()), "expected the repaired pickaxe, got " + repaired);
        return repaired.getDamageValue();
    }

    /**
     * #206 regression: the Tool Forge's own crafting recipe accepts a cobalt storage block as the
     * "M" ingredient -- the new {@code c:storage_blocks/cobalt} tag member -- exactly as it already
     * does for iron/gold/copper, proving the tag additions actually reach the recipe rather than just
     * existing on paper.
     */
    @GameTest(template = "empty")
    public static void forgeCraftsFromACobaltStorageBlock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack brick = new ItemStack(ForgeweaveBlocks.SEARED_BRICKS.get());
        ItemStack cobalt = new ItemStack(ForgeweaveBlocks.COBALT_BLOCK.get());
        ItemStack station = new ItemStack(ForgeweaveItems.TOOL_STATION.get());
        CraftingInput input = CraftingInput.of(3, 3, List.of(
                brick, brick, brick,
                cobalt, station, cobalt,
                cobalt, ItemStack.EMPTY, cobalt));

        ItemStack crafted = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(match -> match.value().assemble(input))
                .orElse(ItemStack.EMPTY);

        helper.assertTrue(crafted.is(ForgeweaveItems.TOOL_FORGE.get()),
                "expected the Tool Forge crafted from a cobalt block, got " + crafted);
        helper.succeed();
    }

    /**
     * Loads a full set of battleaxe parts into a freshly placed {@code station} and returns its menu.
     * {@code ToolConstants.BATTLEAXE}'s own slot order: tough rod, two broad axe heads, tough binding.
     */
    private static ToolStationMenu loadBattleaxeParts(GameTestHelper helper, Block station) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, station);
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(ForgeweaveItems.TOOL_BATTLEAXE.get());
        List<String> materials = List.of("wood", "stone", "stone", "wood");
        for (int i = 0; i < ToolStationMenu.INPUT_SLOTS; i++) {
            blockEntity.container().setItem(i,
                    i < entry.slotCount() ? ToolAssembly.part(entry.part(i), materials.get(i)) : ItemStack.EMPTY);
        }

        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);
        menu.broadcastChanges();
        return menu;
    }

    /** Loads a full set of hammer parts into a freshly placed {@code station} and returns its menu. */
    private static ToolStationMenu loadHammerParts(GameTestHelper helper, Block station) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, station);
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(POS, ToolStationBlockEntity.class);
        // ToolConstants.HAMMER's own slot order: tough rod, hammer head, then its two large plates.
        blockEntity.container().setItem(0, ToolAssembly.part(ForgeweaveItems.PART_TOUGH_TOOL_ROD.get(), "wood"));
        blockEntity.container().setItem(1, ToolAssembly.part(ForgeweaveItems.PART_HAMMER_HEAD.get(), "stone"));
        blockEntity.container().setItem(2, ToolAssembly.part(ForgeweaveItems.PART_LARGE_PLATE.get(), "stone"));
        blockEntity.container().setItem(3, ToolAssembly.part(ForgeweaveItems.PART_LARGE_PLATE.get(), "stone"));

        ToolStationMenu menu = ToolAssembly.menu(helper, player, POS, blockEntity);
        menu.broadcastChanges();
        return menu;
    }
}
