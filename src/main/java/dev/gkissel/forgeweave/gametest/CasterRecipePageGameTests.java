package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.jei.CasterDisplay;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;

/** The seared Caster's page in JEI and EMI (issue #986), on a server because only there the item tags are filled. */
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

    private static List<CasterDisplay> casterPages(GameTestHelper helper) {
        return RecipeViewerContent.build(helper.getLevel().registryAccess()).caster();
    }

    private static CasterDisplay page(GameTestHelper helper, List<CasterDisplay> pages, Item from, Item to) {
        return pages.stream().filter(page -> page.casting().result().is(to)
                        && page.inputs().stream().anyMatch(input -> input.is(from))).findFirst()
                .orElseThrow(() -> new GameTestAssertException("no page from " + from + " to " + to));
    }
}
