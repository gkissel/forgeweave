package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.PatternOrder;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.SECOND;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.assertStatus;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.clear;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.reload;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.smeltery;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.wallTank;

/**
 * Patterns of a storage mod as orders for a Caster (issue #1329): that the cast and the alloy are picked by
 * what really comes out, that a pattern nobody can fill is refused with its items untouched, and that every
 * pattern taken gives at least what it promises, however many share the Caster. No such mod is needed;
 * {@code scripts/compat}'s {@code ae2} pack runs the same thing on a real ME network.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PatternOrderGameTests {
    /** What {@code src/gametest}'s {@code c:gears/iron} tag holds. */
    private static final Item IRON_GEAR = Items.OMINOUS_TRIAL_KEY;
    private static final int INGOT = 144;

    // ------------------------------------------------------------------ picking the cast

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void thePatternPicksTheCastWhateverTheDefaultIs(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        caster.rack().setDefault(CastRack.BASIN);
        assertTaken(helper, caster, pattern(new ItemStack(Items.RAW_IRON, 2), new ItemStack(Items.IRON_INGOT, 3)));
        assertTaken(helper, caster, pattern(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(IRON_GEAR)));
        assertTaken(helper, caster, pattern(new ItemStack(Items.IRON_INGOT, 9), new ItemStack(Items.IRON_BLOCK)));
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots");
        helper.assertValueEqual(count(caster.output(), IRON_GEAR), 1, "gears");
        helper.assertValueEqual(count(caster.output(), Items.IRON_BLOCK), 1, "blocks out of the basin");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void thePatternPicksTheAlloyToo(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = AlloyCasterGameTests.smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        caster.rack().setItem(3, ForgeweaveItems.CAST_NUGGET.toStack());
        PatternOrder nuggets = new PatternOrder(List.of(new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.GOLD_INGOT)),
                List.of(ForgeweaveItems.NUGGET_ROSE_GOLD.toStack(18)));
        PatternOrder ingots = new PatternOrder(List.of(ForgeweaveItems.RAW_COBALT.toStack(2), ForgeweaveItems.RAW_ARDITE.toStack(2)),
                List.of(ForgeweaveItems.INGOT_MANYULLYN.toStack(3)));
        assertTaken(helper, caster, nuggets);
        assertTaken(helper, caster, ingots);
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.NUGGET_ROSE_GOLD.get()), 18, "rose gold nuggets");
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_MANYULLYN.get()), 3, "manyullyn ingots");
        assertRefused(helper, caster, pattern(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT)), "no alloy at all");
        helper.succeed();
    }

    /** Something that stands for several Casters asks them in turn. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theFirstCasterThatCanMakeItGetsIt(GameTestHelper helper) {
        SearedCasterBlockEntity plain = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        AlloyCasterBlockEntity alloys = placeSecond(helper);
        PatternOrder order = new PatternOrder(List.of(ForgeweaveItems.INGOT_COBALT.toStack(), ForgeweaveItems.INGOT_ARDITE.toStack()),
                List.of(ForgeweaveItems.INGOT_MANYULLYN.toStack()));
        helper.assertTrue(order.placeIn(List.of(plain, alloys)), "one of the two can make manyullyn");
        helper.assertTrue(plain.input().isEmpty() && !alloys.input().isEmpty(), "the Alloy Caster got all of it");
        helper.succeed();
    }

    // ------------------------------------------------------------------ what the core gives

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aPatternHasToPromiseWhatTheCoreGives(GameTestHelper helper) {
        PatternOrder three = pattern(new ItemStack(Items.RAW_IRON, 2), new ItemStack(Items.IRON_INGOT, 3));
        PatternOrder four = pattern(new ItemStack(Items.RAW_IRON, 2), new ItemStack(Items.IRON_INGOT, 4));
        SearedCasterBlockEntity caster = racked(helper);
        assertTaken(helper, caster, three);
        assertRefused(helper, caster, four, "a Standard Core only makes 3");

        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
        caster = helper.getBlockEntity(CASTER);
        run(caster);
        caster.output().clearContent();
        assertTaken(helper, caster, four);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 4, "ingots on a Nether Core");
        assertTaken(helper, caster, three);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 8, "the old pattern goes on, with one ingot to spare");
        helper.succeed();
    }

    /** Chainmail boots melt into iron and steel, 2 ingots and 1. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void everyPromisedOutputCounts(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        List<ItemStack> boots = List.of(new ItemStack(Items.CHAINMAIL_BOOTS));
        assertRefused(helper, caster, new PatternOrder(boots, List.of(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.GOLD_INGOT))),
                "gold never comes out");
        assertTaken(helper, caster, new PatternOrder(boots, List.of(new ItemStack(Items.IRON_INGOT, 2), ForgeweaveItems.INGOT_STEEL.toStack())));
        assertRefused(helper, caster, new PatternOrder(boots, List.of()), "a pattern for nothing");
        assertRefused(helper, caster, new PatternOrder(List.of(), List.of(new ItemStack(Items.IRON_INGOT))), "a pattern from nothing");
        helper.succeed();
    }

    // ------------------------------------------------------------------ refusing

    /** Each of these would leave the network waiting, so the items must stay where they are. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCasterThatCannotStartTakesNothing(GameTestHelper helper) {
        PatternOrder ingots = pattern(new ItemStack(Items.RAW_IRON, 2), new ItemStack(Items.IRON_INGOT, 3));
        SearedCasterBlockEntity caster = racked(helper);
        assertRefused(helper, caster, pattern(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_NUGGET, 9)), "no nugget cast");
        assertRefused(helper, caster, pattern(new ItemStack(Items.STICK), new ItemStack(Items.IRON_INGOT)), "a stick doesn't melt");
        assertRefused(helper, caster, pattern(new ItemStack(Items.RAW_IRON, 2000), new ItemStack(Items.IRON_INGOT, 3000)), "no room for that");

        for (int slot = 0; slot < caster.output().getContainerSize(); slot++) {
            caster.output().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        assertRefused(helper, caster, ingots, "a full output");
        caster.output().clearContent();

        BlockPos lever = CASTER.south();
        helper.setBlock(lever, Blocks.REDSTONE_BLOCK);
        assertRefused(helper, caster, ingots, "a redstone signal");
        helper.setBlock(lever, Blocks.AIR);

        SearedTankBlockEntity tank = helper.getBlockEntity(SmelteryGameTests.TANK_POS);
        tank.tank().drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
        assertRefused(helper, caster, ingots, "a cold smeltery");
        tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        assertTaken(helper, caster, ingots);
        run(caster);

        helper.setBlock(new BlockPos(4, 2, 2), Blocks.AIR);
        SearedCasterGameTests.core(helper).updateStructure();
        assertRefused(helper, caster, ingots, "a broken smeltery");
        helper.succeed();
    }

    // ------------------------------------------------------------------ orders that share a metal

    /**
     * Twelve ingots are three gears, and nine slots melt them in two goes with one ingot over. That one
     * goes into the last gear, and the ingots ordered behind them get their own.
     */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aGearAndAnIngotOfOneMetalBothComeOut(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        assertTaken(helper, caster, pattern(new ItemStack(Items.IRON_INGOT, 12), new ItemStack(IRON_GEAR, 3)));
        assertTaken(helper, caster, pattern(new ItemStack(Items.IRON_INGOT, 5), new ItemStack(Items.IRON_INGOT, 5)));
        run(caster);
        helper.assertValueEqual(count(caster.output(), IRON_GEAR), 3, "gears");
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 5, "ingots");
        helper.assertTrue(caster.input().isEmpty() && caster.leftovers().getFluidAmount() == 0, "nothing stays behind");
        helper.succeed();
    }

    /** The cast goes missing with the metal already molten. The order behind may not have it, and nor may a pipe. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void moltenMetalWaitsForItsCast(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        ItemStack gearCast = caster.rack().getItem(1).copy();
        assertTaken(helper, caster, pattern(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(IRON_GEAR)));
        caster.workTick();
        caster.rack().setItem(1, ItemStack.EMPTY);
        assertTaken(helper, caster, pattern(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_INGOT, 2)));
        run(caster);
        caster = reload(helper, CASTER);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 2, "ingots of the order behind");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), 4 * INGOT, "mB waiting for the gear cast");
        assertStatus(helper, caster, "missing_cast");
        IFluidHandler pipe = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                helper.absolutePos(CASTER), Direction.DOWN);
        helper.assertTrue(pipe.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "a pipe gets none of it");
        caster.rack().setItem(5, gearCast);
        run(caster);
        helper.assertValueEqual(count(caster.output(), IRON_GEAR), 1, "gears once the cast is back");
        helper.succeed();
    }

    /** An order for more cobalt than ardite gives the rest back, or a hundred of them would fill the input for good. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void whatAnAlloyHasNoUseForComesBack(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = AlloyCasterGameTests.smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        PatternOrder order = new PatternOrder(List.of(ForgeweaveItems.INGOT_COBALT.toStack(5), ForgeweaveItems.INGOT_ARDITE.toStack(2)),
                List.of(ForgeweaveItems.INGOT_MANYULLYN.toStack(2)));
        assertTaken(helper, caster, order);
        assertTaken(helper, caster, order);
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_MANYULLYN.get()), 4, "manyullyn ingots");
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_COBALT.get()), 6, "cobalt ingots handed back");
        helper.assertTrue(caster.input().isEmpty(), "nothing waits for ardite that nobody ordered");
        helper.succeed();
    }

    /** Dozens of orders for one metal in random order, with a hopper's own iron and reloads in between. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void everyOrderTakenIsPaidInFull(GameTestHelper helper) {
        List<PatternOrder> patterns = List.of(
                pattern(new ItemStack(Items.RAW_IRON, 1), new ItemStack(Items.IRON_INGOT, 1)),
                pattern(new ItemStack(Items.IRON_INGOT, 4), new ItemStack(IRON_GEAR)),
                pattern(new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.IRON_NUGGET, 9)),
                pattern(new ItemStack(Items.RAW_IRON, 6), new ItemStack(Items.IRON_BLOCK)));
        for (int seed = 0; seed < 6; seed++) {
            clear(helper);
            RandomSource random = RandomSource.create(seed);
            SearedCasterBlockEntity caster = racked(helper);
            caster.rack().setItem(2, ForgeweaveItems.CAST_NUGGET.toStack());
            int[] promised = new int[patterns.size()];
            int[] got = new int[patterns.size()];
            int metalIn = 0;
            int metalOut = 0;
            int[] worth = {216, 4 * INGOT, INGOT, 6 * 216};
            // Orders come in for 3000 steps, and then it has all the time it needs to finish what it took.
            for (int step = 0; step < 3000 || step < 100_000 && !(caster.input().isEmpty() && caster.batch() == null); step++) {
                if (step < 3000 && random.nextInt(50) == 0) {
                    int which = random.nextInt(patterns.size());
                    if (patterns.get(which).placeIn(List.of(caster))) {
                        promised[which] += patterns.get(which).outputs().getFirst().getCount();
                        metalIn += worth[which];
                    }
                }
                if (step < 3000 && random.nextInt(150) == 0 && caster.accept(List.of(new ItemStack(Items.RAW_IRON)), CastTarget.DEFAULT, false)) {
                    metalIn += 216;
                }
                refuel(helper);
                caster.workTick();
                if (random.nextInt(90) == 0) {
                    caster = reload(helper, CASTER);
                }
                metalOut += collect(caster, patterns, got);
            }
            for (int step = 0; step < 500; step++) { // the last pours need no batch
                caster.workTick();
                metalOut += collect(caster, patterns, got);
            }
            helper.assertTrue(caster.input().isEmpty() && caster.batch() == null,
                    "seed " + seed + ": every order is done, but it says " + caster.status().text().getString());
            helper.assertValueEqual(metalOut + caster.leftovers().getFluidAmount(), metalIn, "seed " + seed + ": mB of iron");
            for (int which = 0; which < promised.length; which++) {
                helper.assertTrue(promised[which] > 0 && got[which] >= promised[which], "seed " + seed + ": promised " + promised[which]
                        + " of " + patterns.get(which).outputs().getFirst() + ", got " + got[which]);
            }
        }
        helper.succeed();
    }

    private static void refuel(GameTestHelper helper) {
        wallTank(helper).fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
    }

    /** Empties the output into {@code got} and returns what it is worth in mB. */
    private static int collect(CasterBlockEntity caster, List<PatternOrder> patterns, int[] got) {
        int[] price = {INGOT, 4 * INGOT, 16, 9 * INGOT};
        int metal = 0;
        for (int which = 0; which < got.length; which++) {
            int count = count(caster.output(), patterns.get(which).outputs().getFirst().getItem());
            got[which] += count;
            metal += count * price[which];
        }
        caster.output().clearContent();
        return metal;
    }

    // ------------------------------------------------------------------ rigs

    /** A formed smeltery with an ingot and a gear cast in its Caster. */
    private static SearedCasterBlockEntity racked(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        caster.rack().setItem(1, ForgeweaveItems.CAST_GEAR.toStack());
        return caster;
    }

    private static AlloyCasterBlockEntity placeSecond(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = AlloyCasterGameTests.placeCaster(helper, SECOND, Direction.SOUTH);
        SearedCasterGameTests.core(helper).updateStructure();
        return caster;
    }

    private static PatternOrder pattern(ItemStack input, ItemStack output) {
        return new PatternOrder(List.of(input), List.of(output));
    }

    private static void assertTaken(GameTestHelper helper, CasterBlockEntity caster, PatternOrder order) {
        helper.assertTrue(order.placeIn(List.of(caster)), "expected the Caster to take " + order);
    }

    private static void assertRefused(GameTestHelper helper, CasterBlockEntity caster, PatternOrder order, String why) {
        int before = caster.input().getItems().stream().mapToInt(ItemStack::getCount).sum();
        helper.assertFalse(order.placeIn(List.of(caster)), "refused: " + why);
        helper.assertValueEqual(caster.input().getItems().stream().mapToInt(ItemStack::getCount).sum(), before, "items inside after " + why);
    }
}
