package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.Alloy;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.CasterDisplay;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;

/** The Casters' pages in JEI and EMI (issue #986), on a server because only there the item tags are filled. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class CasterRecipePageGameTests {
    @GameTest(template = "empty")
    public static void theRecipePageCountsWholeItemsForEveryCore(GameTestHelper helper) {
        List<CasterDisplay> pages = casterPages(helper);
        CasterDisplay ore = page(helper, pages, Items.RAW_IRON, Items.IRON_INGOT);
        helper.assertTrue(ore.scalesWithCore() && !ore.usesBasin(), "raw iron gives more under a better core");
        int[][] perCore = {{2, 3}, {1, 2}, {2, 5}, {1, 3}};
        for (SmelteryCore core : SmelteryCore.values()) {
            CasterDisplay.Counts counts = ore.counts(core);
            helper.assertValueEqual(counts.inputCount(), perCore[core.ordinal()][0], "raw iron under " + core);
            helper.assertValueEqual(counts.outputs().getFirst().getCount(), perCore[core.ordinal()][1], "ingots under " + core);
        }

        CasterDisplay block = page(helper, pages, Items.IRON_INGOT, Items.IRON_BLOCK);
        helper.assertTrue(block.usesBasin() && !block.scalesWithCore(), "an iron block comes out of the basin on any core");
        helper.assertValueEqual(block.counts(SmelteryCore.DEEP).inputCount(), 9, "ingots for a block");

        for (CasterDisplay each : pages) {
            for (SmelteryCore core : SmelteryCore.values()) {
                CasterDisplay.Counts counts = each.counts(core);
                helper.assertValueEqual(counts.fluidAmount() % each.casting().amount(), 0,
                        "mB left over from " + each.inputs().getFirst() + " under " + core);
                helper.assertTrue(counts.inputCount() > 0 && counts.inputCount() <= CasterInput.SLOTS * 64,
                        counts.inputCount() + " of " + each.inputs().getFirst() + " do not fit the input");
            }
        }

        boolean before = ForgeweaveConfig.SEARED_CASTER.get();
        ForgeweaveConfig.SEARED_CASTER.set(false);
        try {
            helper.assertTrue(casterPages(helper).isEmpty(), "no pages while the Caster is switched off");
        } finally {
            ForgeweaveConfig.SEARED_CASTER.set(before);
        }
        helper.succeed();
    }

    /** Whole items of every metal in, whole casts out, and nothing over: what an autocrafting pattern needs. */
    @GameTest(template = "empty")
    public static void theAlloyPageCountsWholeItemsForEveryCore(GameTestHelper helper) {
        List<CasterDisplay> pages = RecipeViewerContent.build(helper.getLevel().registryAccess()).alloyCaster();
        CasterDisplay ore = alloyPage(pages, ForgeweaveItems.INGOT_MANYULLYN.get(), true);
        int[][] perCore = {{2, 3}, {1, 2}, {2, 5}, {1, 3}};
        for (SmelteryCore core : SmelteryCore.values()) {
            CasterDisplay.Counts counts = ore.counts(core);
            int each = perCore[core.ordinal()][0];
            helper.assertValueEqual(counts.inputCounts(), List.of(each, each), "raw cobalt and raw ardite under " + core);
            helper.assertValueEqual(counts.outputs().getFirst().getCount(), perCore[core.ordinal()][1], "ingots under " + core);
        }
        CasterDisplay ingots = alloyPage(pages, ForgeweaveItems.INGOT_MANYULLYN.get(), false);
        helper.assertValueEqual(ingots.counts(SmelteryCore.DEEP).inputCounts(), List.of(1, 1), "ingots of each");
        helper.assertValueEqual(ingots.counts(SmelteryCore.DEEP).outputs().getFirst().getCount(), 1, "ingots out of those");
        CasterDisplay pigIron = alloyPage(pages, ForgeweaveItems.INGOT_PIG_IRON.get(), false);
        helper.assertValueEqual(pigIron.counts(SmelteryCore.STANDARD).inputCounts(), List.of(2, 2, 1), "iron, blood and clay for two");

        // Dirty dust scales with the core too, but the ore page of a metal with an ore is about the ore.
        TagKey<Item> dirtyDusts = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "dirty_dusts"));
        for (CasterDisplay page : pages) {
            for (int input = 0; input < page.inputSlots(); input++) {
                helper.assertTrue(page.inputs(input).stream().noneMatch(item -> item.is(dirtyDusts)),
                        "a page for " + page.casting().result() + " starts from " + page.inputs(input));
            }
            AlloyRecipe alloy = page.alloy();
            for (SmelteryCore core : SmelteryCore.values()) {
                CasterDisplay.Counts counts = page.counts(core);
                int mixes = counts.fluidAmounts().getFirst() / alloy.inputs().getFirst().getAmount();
                for (int input = 0; input < page.inputSlots(); input++) {
                    helper.assertValueEqual(counts.fluidAmounts().get(input), mixes * alloy.inputs().get(input).getAmount(),
                            "mB of input " + input + " for " + page.casting().result() + " under " + core);
                }
                ItemStack result = page.casting().result();
                helper.assertValueEqual(counts.outputs().getFirst().getCount() * page.casting().amount(),
                        mixes * alloy.result().getAmount() * result.getCount(), "mB cast into " + result + " under " + core);
                helper.assertTrue(counts.inputCounts().stream().mapToInt(count -> (count + 63) / 64).sum() <= CasterInput.SLOTS,
                        counts.inputCounts() + " for " + result + " do not fit the input");
            }
        }

        boolean before = ForgeweaveConfig.SEARED_CASTER.get();
        ForgeweaveConfig.SEARED_CASTER.set(false);
        try {
            helper.assertTrue(RecipeViewerContent.build(helper.getLevel().registryAccess()).alloyCaster().isEmpty(),
                    "no pages while the Casters are switched off");
        } finally {
            ForgeweaveConfig.SEARED_CASTER.set(before);
        }
        helper.succeed();
    }

    /** Every alloy an Alloy Caster offers has a page, and no page shows one it doesn't. */
    @GameTest(template = "empty")
    public static void theAlloyPagesAreTheAlloysOnOffer(GameTestHelper helper) {
        Set<AlloyRecipe> shown = RecipeViewerContent.build(helper.getLevel().registryAccess()).alloyCaster().stream()
                .map(CasterDisplay::alloy).collect(Collectors.toSet());
        Set<AlloyRecipe> offered = CasterRecipes.of(helper.getLevel().registryAccess()).alloys().stream()
                .map(Alloy::recipe).collect(Collectors.toSet());
        helper.assertValueEqual(shown, offered, "alloys with a page");
        helper.succeed();
    }

    private static CasterDisplay alloyPage(List<CasterDisplay> pages, Item to, boolean ore) {
        return pages.stream().filter(page -> page.casting().result().is(to) && page.scalesWithCore() == ore).findFirst()
                .orElseThrow(() -> new GameTestAssertException("no page for " + to));
    }

    private static List<CasterDisplay> casterPages(GameTestHelper helper) {
        return RecipeViewerContent.build(helper.getLevel().registryAccess()).caster();
    }

    private static CasterDisplay page(GameTestHelper helper, List<CasterDisplay> pages, Item from, Item to) {
        return pages.stream().filter(page -> page.casting().result().is(to)
                        && page.inputs().stream().anyMatch(input -> input.is(from))).findFirst()
                .orElseThrow(() -> new GameTestAssertException("no page from " + from + " to " + to));
    }
}
