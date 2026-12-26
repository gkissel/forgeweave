package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.IngredientOrder;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.smeltery;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.wallTank;

/**
 * Orders that name no result, as a storage mod gives them that can't tell which one it wants: which cast and
 * which alloy they get, and that nothing but the items and the selection changes that.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class IngredientOrderGameTests {
    /** What {@code src/gametest}'s {@code c:gears/iron} tag holds. */
    private static final Item IRON_GEAR = Items.OMINOUS_TRIAL_KEY;

    /** 4 iron ingots are a gear or 4 ingots, and 9 are also a block. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theSelectedCastDecides(GameTestHelper helper) {
        SearedCasterBlockEntity caster = formed(helper);
        assertTaken(helper, caster, new ItemStack(Items.IRON_INGOT, 4));
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 4, "ingots");
        caster.output().clearContent();

        caster.selectCast(CastTarget.of(ForgeweaveItems.CAST_GEAR.get()));
        assertTaken(helper, caster, new ItemStack(Items.IRON_INGOT, 4));
        run(caster);
        helper.assertValueEqual(count(caster.output(), IRON_GEAR), 1, "gears");
        caster.output().clearContent();

        caster.selectCast(CastTarget.BASIN);
        assertRefused(helper, caster, "the basin can't use so little", new ItemStack(Items.IRON_INGOT, 4));
        assertTaken(helper, caster, new ItemStack(Items.IRON_INGOT, 9));
        caster.selectCast(CastTarget.of(ForgeweaveItems.CAST_INGOT.get()));
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_BLOCK), 1, "blocks, whatever is selected by then");
        helper.succeed();
    }

    /** There is room for gears, but ingots are selected. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFullOutputDoesNotChangeTheCast(GameTestHelper helper) {
        SearedCasterBlockEntity caster = formed(helper);
        for (int slot = 0; slot < caster.output().getContainerSize(); slot++) {
            caster.output().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        caster.output().setItem(0, new ItemStack(IRON_GEAR));
        assertRefused(helper, caster, "no room for ingots", new ItemStack(Items.IRON_INGOT, 4));
        caster.output().setItem(1, ItemStack.EMPTY);
        assertTaken(helper, caster, new ItemStack(Items.IRON_INGOT, 4));
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 4, "ingots");
        helper.succeed();
    }

    /** The items say which alloy, and the picked one is another. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theItemsSayWhichAlloy(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = AlloyCasterGameTests.smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        assertTaken(helper, caster, ForgeweaveItems.RAW_COBALT.toStack(2), ForgeweaveItems.RAW_ARDITE.toStack(2));
        caster.selectCast(CastTarget.of(ForgeweaveItems.CAST_NUGGET.get()));
        assertTaken(helper, caster, new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.GOLD_INGOT));
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_MANYULLYN.get()), 3, "manyullyn ingots");
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.NUGGET_ROSE_GOLD.get()), 18, "rose gold nuggets");
        assertRefused(helper, caster, "no alloy at all", new ItemStack(Items.IRON_INGOT));
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCasterThatCannotStartTakesNothing(GameTestHelper helper) {
        SearedCasterBlockEntity caster = formed(helper);
        ItemStack iron = new ItemStack(Items.RAW_IRON, 2);
        assertRefused(helper, caster, "a stick doesn't melt", new ItemStack(Items.STICK));
        assertRefused(helper, caster, "nothing ordered");
        assertRefused(helper, caster, "no room for that", new ItemStack(Items.RAW_IRON, 2000));

        BlockPos lever = CASTER.south();
        helper.setBlock(lever, Blocks.REDSTONE_BLOCK);
        assertRefused(helper, caster, "a redstone signal", iron);
        helper.setBlock(lever, Blocks.AIR);

        wallTank(helper).drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
        assertRefused(helper, caster, "a cold smeltery", iron);
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCasterIsDoneOnceItsResultsAreGone(GameTestHelper helper) {
        SearedCasterBlockEntity caster = formed(helper);
        helper.assertTrue(caster.isDone(), "nothing to do yet");
        assertTaken(helper, caster, new ItemStack(Items.RAW_IRON, 2));
        helper.assertFalse(caster.isDone(), "items waiting");
        caster.workTick();
        helper.assertTrue(caster.input().isEmpty() && !caster.isDone(), "items melting");
        run(caster);
        helper.assertFalse(caster.isDone(), "results in the output");
        caster.output().clearContent();
        helper.assertTrue(caster.isDone(), "all of it done");
        helper.succeed();
    }

    // ------------------------------------------------------------------ rigs

    /** In a formed smeltery, with the ingot cast selected as in every new Caster. */
    private static SearedCasterBlockEntity formed(GameTestHelper helper) {
        return smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
    }

    private static int inside(CasterBlockEntity caster) {
        return caster.input().getItems().stream().mapToInt(ItemStack::getCount).sum();
    }

    private static void assertTaken(GameTestHelper helper, CasterBlockEntity caster, ItemStack... items) {
        IngredientOrder order = new IngredientOrder(List.of(items));
        int before = inside(caster);
        helper.assertTrue(order.placeIn(caster, "ae2", true), "expected the Caster to say yes to " + order);
        helper.assertValueEqual(inside(caster), before, "items inside after only asking");
        helper.assertTrue(order.placeIn(caster, "ae2", false), "expected the Caster to take " + order);
        int ordered = List.of(items).stream().mapToInt(ItemStack::getCount).sum();
        helper.assertValueEqual(inside(caster), before + ordered, "items inside after " + order);
    }

    private static void assertRefused(GameTestHelper helper, CasterBlockEntity caster, String why, ItemStack... items) {
        IngredientOrder order = new IngredientOrder(List.of(items));
        int before = inside(caster);
        helper.assertFalse(order.placeIn(caster, "ae2", true), "says no: " + why);
        helper.assertFalse(order.placeIn(caster, "ae2", false), "refused: " + why);
        helper.assertValueEqual(inside(caster), before, "items inside after " + why);
    }
}
