package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Covers issue #506 (T75, parity audit): upstream {@code listAllTables}. A bare unit test's
 * {@code Bootstrap.bootStrap()} never binds real item tags ({@code
 * ForgeweaveCreativeTabTest} only exercises the "tag absent" fallback), so this drives {@link
 * ForgeweaveCreativeTab#addGeneralItems} from a real GameTest server, which has actually loaded
 * {@code #minecraft:planks}/{@code #minecraft:logs}.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ForgeweaveCreativeTabGameTests {

    private static List<ItemStack> build(GameTestHelper helper, boolean listAllTableVariants) {
        CreativeModeTab.ItemDisplayParameters parameters =
                new CreativeModeTab.ItemDisplayParameters(FeatureFlags.VANILLA_SET, true, helper.getLevel().registryAccess());
        List<ItemStack> displayed = new ArrayList<>();
        ForgeweaveCreativeTab.addGeneralItems(parameters, (stack, visibility) -> displayed.add(stack), listAllTableVariants);
        return displayed;
    }

    private static List<ItemStack> stacksOf(List<ItemStack> displayed, Item item) {
        return displayed.stream().filter(stack -> stack.is(item)).toList();
    }

    /**
     * CC:Tweaked and other mods rebuild every creative tab on {@code ServerStarted}, and a dedicated
     * server never loads a {@code CLIENT} config. This test server doesn't either, so it runs the same
     * rebuild that crashed there.
     */
    @GameTest(template = "empty")
    public static void tabsRebuildOnAServerWithoutTheClientConfig(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.assertFalse(ForgeweaveClientConfig.SPEC.isLoaded(), "this test needs the client config unloaded");
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
        helper.assertFalse(ForgeweaveCreativeTab.PARTS.get().getDisplayItems().isEmpty(),
                "the parts tab should still fill");
        helper.succeed();
    }

    /**
     * Issue #1491: the Classic Preset going on or off changes the tabs the next time the game asks for
     * them, and an option no tab reads does not make it build them again. {@code CreativeTabRefresh}
     * makes the same call from the client's config event, which a test server never gets.
     */
    @GameTest(template = "empty")
    public static void tabsFollowTheClassicPresetWithoutARejoin(GameTestHelper helper) {
        boolean classic = ForgeweaveConfig.CLASSIC.get();
        boolean fusion = ForgeweaveConfig.DRACONIC_FUSION.get();
        ForgeweaveConfig.CLASSIC.set(false);
        try {
            ForgeweaveCreativeTab.refreshAfterConfigChange();
            askForTabs(helper);
            assertListed(helper, true, "before classic");
            helper.assertFalse(askForTabs(helper), "nothing changed, so the game must keep the tabs it has");

            ForgeweaveConfig.CLASSIC.set(true);
            ForgeweaveCreativeTab.refreshAfterConfigChange();
            helper.assertTrue(askForTabs(helper), "classic going on must have the game build the tabs again");
            assertListed(helper, false, "under classic");

            ForgeweaveConfig.CLASSIC.set(false);
            ForgeweaveCreativeTab.refreshAfterConfigChange();
            helper.assertTrue(askForTabs(helper), "classic going off must have the game build the tabs again");
            assertListed(helper, true, "after classic");

            ForgeweaveConfig.DRACONIC_FUSION.set(!fusion);
            ForgeweaveCreativeTab.refreshAfterConfigChange();
            helper.assertFalse(askForTabs(helper), "no tab reads draconicFusion, so changing it must build nothing");
        } finally {
            ForgeweaveConfig.CLASSIC.set(classic);
            ForgeweaveConfig.DRACONIC_FUSION.set(fusion);
            ForgeweaveCreativeTab.refreshAfterConfigChange();
        }
        helper.succeed();
    }

    /** What the creative screen does when it opens and on every tick; true if the tabs were built again. */
    private static boolean askForTabs(GameTestHelper helper) {
        var level = helper.getLevel();
        return CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
    }

    /** Checks armor and the Casters, in their own tabs and in the search tab the creative search is filled from. */
    private static void assertListed(GameTestHelper helper, boolean listed, String when) {
        ItemStack caster = new ItemStack(ForgeweaveItems.SEARED_CASTER.get());
        helper.assertValueEqual(ForgeweaveCreativeTab.SMELTERY.get().contains(caster), listed,
                "Seared Caster in the smeltery tab " + when);
        helper.assertValueEqual(CreativeModeTabs.searchTab().contains(caster), listed,
                "Seared Caster in the search tab " + when);
        helper.assertValueEqual(ForgeweaveCreativeTab.TOOLS.get().getDisplayItems().stream()
                .anyMatch(stack -> stack.is(ForgeweaveItems.ARMOR_HELMET.get())), listed, "helmet in the tools tab " + when);
        helper.assertTrue(ForgeweaveCreativeTab.TOOLS.get().contains(new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get())),
                "the pickaxe must be listed " + when);
    }

    @GameTest(template = "empty")
    public static void listAllTableVariantsListsOneStencilTableAndPartBuilderPerPlankAndLog(GameTestHelper helper) {
        List<ItemStack> displayed = build(helper, true);

        int planks = BuiltInRegistries.ITEM.getTag(ItemTags.PLANKS).map(tag -> tag.size()).orElse(0);
        int logs = BuiltInRegistries.ITEM.getTag(ItemTags.LOGS).map(tag -> tag.size()).orElse(0);
        helper.assertTrue(planks > 1, "expected the game to have more than one plank type loaded");
        helper.assertTrue(logs > 1, "expected the game to have more than one log type loaded");

        helper.assertValueEqual(stacksOf(displayed, ForgeweaveItems.STENCIL_TABLE.get()).size(), planks,
                "expected one Stencil Table variant per plank");
        helper.assertValueEqual(stacksOf(displayed, ForgeweaveItems.PART_BUILDER.get()).size(), logs,
                "expected one Part Builder variant per log");

        boolean everyVariantHasATexture = stacksOf(displayed, ForgeweaveItems.STENCIL_TABLE.get()).stream()
                .allMatch(stack -> stack.get(ForgeweaveDataComponents.TEXTURE.get()) != null);
        helper.assertTrue(everyVariantHasATexture, "expected every listed Stencil Table variant to carry a TEXTURE component");

        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void listAllTableVariantsOffListsOnlyOneStencilTableAndPartBuilder(GameTestHelper helper) {
        List<ItemStack> displayed = build(helper, false);

        helper.assertValueEqual(stacksOf(displayed, ForgeweaveItems.STENCIL_TABLE.get()).size(), 1,
                "expected exactly one Stencil Table with listAllTableVariants off");
        helper.assertValueEqual(stacksOf(displayed, ForgeweaveItems.PART_BUILDER.get()).size(), 1,
                "expected exactly one Part Builder with listAllTableVariants off");

        helper.succeed();
    }

    /** Upstream never expands the Crafting Station or Tool Station: both stay a single boring entry. */
    @GameTest(template = "empty")
    public static void craftingStationAndToolStationAreNeverExpanded(GameTestHelper helper) {
        List<ItemStack> displayed = build(helper, true);

        helper.assertValueEqual(stacksOf(displayed, ForgeweaveItems.CRAFTING_STATION.get()).size(), 1,
                "expected the Crafting Station to stay a single entry even with listAllTableVariants on");
        helper.assertValueEqual(stacksOf(displayed, ForgeweaveItems.TOOL_STATION.get()).size(), 1,
                "expected the Tool Station to stay a single entry even with listAllTableVariants on");

        helper.succeed();
    }
}
