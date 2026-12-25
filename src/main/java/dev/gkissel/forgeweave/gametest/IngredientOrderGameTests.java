package dev.gkissel.forgeweave.gametest;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.IngredientOrder;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.smeltery;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.wallTank;

/**
 * Orders that name no result, as Refined Storage's Autocrafters give them (issue #1330): which cast and which
 * alloy they get, and that nothing but the items and the rack changes that. No such mod is needed;
 * {@code scripts/compat}'s {@code rs2} pack runs the same thing on a real network.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class IngredientOrderGameTests {
    /** What {@code src/gametest}'s {@code c:gears/iron} tag holds. */
    private static final Item IRON_GEAR = Items.OMINOUS_TRIAL_KEY;

    /** 2 raw iron are too little for a gear or a block, so the ingot cast it is, although the gear is the default. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theOnlyCastThatFitsIsUsed(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        caster.rack().setDefault(1);
        assertTaken(helper, caster, new ItemStack(Items.RAW_IRON, 2));
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots");
        helper.succeed();
    }

    /** 4 iron ingots are a gear or 4 ingots, and 9 are also a block. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theDefaultCastDecidesBetweenSeveral(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        caster.rack().setDefault(1);
        assertTaken(helper, caster, new ItemStack(Items.IRON_INGOT, 4));
        run(caster);
        helper.assertValueEqual(count(caster.output(), IRON_GEAR), 1, "gears");
        caster.output().clearContent();

        caster.rack().setDefault(CastRack.BASIN);
        assertRefused(helper, caster, "the basin can't use so little", new ItemStack(Items.IRON_INGOT, 4));
        assertTaken(helper, caster, new ItemStack(Items.IRON_INGOT, 9));
        caster.rack().setDefault(0);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_BLOCK), 1, "blocks, whatever the default is by then");
        helper.succeed();
    }

    /** With room for gears only, the ingot cast is still one of two that fit. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFullOutputDoesNotChangeTheCast(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        for (int slot = 0; slot < caster.output().getContainerSize(); slot++) {
            caster.output().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        caster.output().setItem(0, new ItemStack(IRON_GEAR));
        assertRefused(helper, caster, "no room for ingots, the default", new ItemStack(Items.IRON_INGOT, 4));
        caster.output().setItem(1, ItemStack.EMPTY);
        assertTaken(helper, caster, new ItemStack(Items.IRON_INGOT, 4));
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 4, "ingots");
        helper.succeed();
    }

    /** The items say which alloy, and the picked one is another. Rose gold fits the ingot and the nugget cast. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theItemsSayWhichAlloy(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = AlloyCasterGameTests.smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        assertTaken(helper, caster, ForgeweaveItems.RAW_COBALT.toStack(2), ForgeweaveItems.RAW_ARDITE.toStack(2));
        caster.rack().setItem(3, ForgeweaveItems.CAST_NUGGET.toStack());
        caster.rack().setDefault(3);
        assertTaken(helper, caster, new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.GOLD_INGOT));
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_MANYULLYN.get()), 3, "manyullyn ingots");
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.NUGGET_ROSE_GOLD.get()), 18, "rose gold nuggets");
        assertRefused(helper, caster, "no alloy at all", new ItemStack(Items.IRON_INGOT));
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCasterThatCannotStartTakesNothing(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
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

    /** What an Autocrafter waits for between two orders when it is set to do so. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCasterIsDoneOnceItsResultsAreGone(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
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

    /**
     * An Autocrafter gives all the items to every way in it finds, so a Caster next to one may only have the
     * one that takes orders, or it would get everything twice. Reinforced deepslate stands in for it here.
     */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAutocrafterFindsNoInventory(GameTestHelper helper) {
        racked(helper);
        Direction side = Direction.SOUTH;
        IItemHandler before = itemsAt(helper, side);
        helper.assertTrue(before != null, "an inventory for everyone else");
        helper.setBlock(CASTER.relative(side), Blocks.REINFORCED_DEEPSLATE);
        helper.assertTrue(itemsAt(helper, side) == null, "none for an Autocrafter");
        helper.assertTrue(itemsAt(helper, Direction.UP) != null, "the other sides stay as they are");
        try {
            ForgeweaveConfig.REFINED_STORAGE_AUTOCRAFTING.set(false);
            helper.assertTrue(itemsAt(helper, side) != null, "the inventory is back with the toggle off");
        } finally {
            ForgeweaveConfig.REFINED_STORAGE_AUTOCRAFTING.set(true);
        }
        helper.setBlock(CASTER.relative(side), Blocks.AIR);
        helper.assertTrue(itemsAt(helper, side) != null, "the inventory is back without the Autocrafter");
        helper.succeed();
    }

    @Nullable
    private static IItemHandler itemsAt(GameTestHelper helper, Direction side) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(CASTER), side);
    }

    // ------------------------------------------------------------------ rigs

    /** An ingot cast, which is the default, and a gear cast. */
    private static SearedCasterBlockEntity racked(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        caster.rack().setItem(1, ForgeweaveItems.CAST_GEAR.toStack());
        return caster;
    }

    private static int inside(CasterBlockEntity caster) {
        return caster.input().getItems().stream().mapToInt(ItemStack::getCount).sum();
    }

    private static void assertTaken(GameTestHelper helper, CasterBlockEntity caster, ItemStack... items) {
        IngredientOrder order = new IngredientOrder(List.of(items));
        int before = inside(caster);
        helper.assertTrue(order.placeIn(List.of(caster), true), "expected the Caster to say yes to " + order);
        helper.assertValueEqual(inside(caster), before, "items inside after only asking");
        helper.assertTrue(order.placeIn(List.of(caster), false), "expected the Caster to take " + order);
        int ordered = List.of(items).stream().mapToInt(ItemStack::getCount).sum();
        helper.assertValueEqual(inside(caster), before + ordered, "items inside after " + order);
    }

    private static void assertRefused(GameTestHelper helper, CasterBlockEntity caster, String why, ItemStack... items) {
        IngredientOrder order = new IngredientOrder(List.of(items));
        int before = inside(caster);
        helper.assertFalse(order.placeIn(List.of(caster), true), "says no: " + why);
        helper.assertFalse(order.placeIn(List.of(caster), false), "refused: " + why);
        helper.assertValueEqual(inside(caster), before, "items inside after " + why);
    }
}
