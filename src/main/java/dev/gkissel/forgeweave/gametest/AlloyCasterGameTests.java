package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryTank;
import dev.gkissel.forgeweave.caster.Alloy;
import dev.gkissel.forgeweave.caster.AlloyLook;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.AlloyCasterMenu;

import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.BEFORE_CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.assertStatus;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.burnTicks;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.clear;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.core;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.dropped;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.items;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.lightUp;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.reload;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.steps;

/**
 * The Alloy Caster (issue #986) in real multiblocks: that it mixes in the alloy's ratio and nothing else,
 * that no alloy gets in the way of another, and that metal is neither lost nor made on any path. What it
 * shares with the seared Caster is covered by {@link SearedCasterGameTests} and {@link CasterSidesGameTests}.
 *
 * <p>Manyullyn is the usual example: 2 of cobalt and 2 of ardite make 2, so a mB of it holds one of each.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class AlloyCasterGameTests {
    private static final int INGOT = 144;
    private static final int RAW_STANDARD = 216;

    static final Identifier MANYULLYN = alloy("manyullyn");
    private static final Identifier ROSE_GOLD = alloy("rose_gold");
    private static final Identifier PIG_IRON = alloy("pig_iron");
    private static final Identifier QUEENS_SLIME = alloy("queens_slime");

    // ------------------------------------------------------------------ mixing

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void oresGoInAndTheAlloyComesOut(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        insert(helper, ForgeweaveItems.RAW_COBALT.toStack(2), ForgeweaveItems.RAW_ARDITE.toStack(2));
        run(caster);
        helper.assertValueEqual(count(caster.output(), manyullyn()), 3, "ingots from 432 mB of each metal");
        helper.assertTrue(caster.input().isEmpty() && caster.leftovers().getFluidAmount() == 0, "nothing stays behind");
        helper.assertTrue(burnTicks(helper) > 0, "it burned the smeltery's fuel");
        helper.assertTrue(core(helper).tank().getFluidAmount() == 0, "and left the smeltery's tank alone");
        helper.succeed();
    }

    /** Three metals in an odd ratio, 144 iron to 40 blood to 72 clay, with more than enough of each. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void itMeltsNoMoreThanTheRatioAsksFor(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        helper.assertTrue(caster.pickAlloy(PIG_IRON), "pig iron is on offer");
        insert(helper, new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.ROTTEN_FLESH, 20), new ItemStack(Items.CLAY_BALL, 20));
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_PIG_IRON.get()), 4, "ingots, one per iron");
        helper.assertValueEqual(count(caster.input(), Items.ROTTEN_FLESH), 16, "rotten flesh left");
        helper.assertValueEqual(count(caster.input(), Items.CLAY_BALL), 18, "clay left");
        assertStatus(helper, caster, "needs_fluid");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aMissingMetalMeltsAndMixesNothing(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        insert(helper, ForgeweaveItems.RAW_COBALT.toStack(5));
        run(caster);
        helper.assertTrue(caster.batch() == null && caster.output().isEmpty(), "cobalt alone makes nothing");
        helper.assertValueEqual(count(caster.input(), ForgeweaveItems.RAW_COBALT.get()), 5, "raw cobalt still waiting");
        helper.assertValueEqual(burnTicks(helper), 0, "burn ticks for nothing");
        assertStatus(helper, caster, "needs_fluid");
        helper.assertFalse(caster.canTake(new ItemStack(Items.RAW_IRON), CastTarget.DEFAULT), "iron is no part of manyullyn");
        helper.succeed();
    }

    /** One block takes eighteen ingots, and this smeltery melts nine at a time. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCastTooBigForOneCycleTakesTwo(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, CastTarget.BASIN, MANYULLYN, cobalt(9), ardite(9));
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.MANYULLYN_BLOCK.get()), 1, "blocks");
        helper.assertTrue(caster.input().isEmpty() && caster.leftovers().getFluidAmount() == 0, "nothing stays behind");
        helper.succeed();
    }

    // ------------------------------------------------------------------ casts

    /** Every cast is there, like in a seared Caster, and all that an alloy fits make something. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void everyCastIsBuiltInAndCasts(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        CasterRecipes recipes = CasterRecipes.of(helper.getLevel().registryAccess());
        helper.assertValueEqual(caster.selectedCast(), ingotCast(), "the cast a new Caster starts on");
        List<String> without = new ArrayList<>();
        for (CastTarget cast : caster.casts()) {
            helper.assertTrue(caster.selectCast(cast) && caster.selectedCast().equals(cast), "selected: " + cast.key());
            Alloy alloy = recipes.alloys().stream().filter(each -> recipes.casting(cast, each.product()) != null).findFirst().orElse(null);
            if (alloy == null) {
                without.add(cast.key());
                continue;
            }
            CastingRecipe recipe = recipes.casting(cast, alloy.product());
            caster.pickAlloy(alloy.id());
            fill(caster, alloy.product(), recipe.amount());
            run(caster);
            helper.assertValueEqual(count(caster.output(), recipe.result().getItem()), recipe.result().getCount(), "made with " + cast.key());
            caster.output().clearContent();
        }
        helper.assertValueEqual(without, List.of("forgeweave:cast_gem"), "casts that no alloy is made for");
        caster.selectCast(CastTarget.BASIN);
        helper.assertValueEqual(SearedCasterGameTests.<AlloyCasterBlockEntity>reload(helper, CASTER).selectedCast(), CastTarget.BASIN, "selected after a reload");
        helper.succeed();
    }

    // ------------------------------------------------------------------ orders

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anOrderCarriesItsAlloyAndItsCast(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        CastTarget nuggets = CastTarget.of(ForgeweaveItems.CAST_NUGGET.get());
        order(helper, caster, nuggets, ROSE_GOLD, new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.GOLD_INGOT));
        order(helper, caster, ingotCast(), MANYULLYN, cobalt(1), ardite(1));
        caster = reload(helper, CASTER);
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.NUGGET_ROSE_GOLD.get()), 18, "nuggets of the first order");
        helper.assertValueEqual(count(caster.output(), manyullyn()), 1, "ingots of the second");
        helper.assertValueEqual(caster.pickedAlloy().id(), MANYULLYN, "the player's pick is left alone");
        helper.assertValueEqual(caster.selectedCast(), ingotCast(), "and so is the selected cast");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anOrderIsTakenWholeOrNotAtAll(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        helper.assertFalse(caster.accept(List.of(cobalt(1)), ingotCast(), MANYULLYN, false), "half an alloy");
        helper.assertFalse(caster.accept(List.of(cobalt(1), ardite(1), new ItemStack(Items.IRON_INGOT)), ingotCast(), MANYULLYN, false),
                "an item that is no part of it");
        helper.assertFalse(caster.accept(List.of(cobalt(1), ardite(1)), CastTarget.of(ForgeweaveItems.CAST_GEM.get()), MANYULLYN, false),
                "a cast the alloy has no recipe for");
        helper.assertFalse(caster.accept(List.of(cobalt(1), ardite(1)), CastTarget.DEFAULT, MANYULLYN, false), "no cast named");
        helper.assertFalse(caster.accept(List.of(cobalt(1), ardite(1)), ingotCast(), alloy("obsidian"), false), "an alloy nobody offers");
        helper.assertFalse(caster.accept(List.of(cobalt(64 * 5), ardite(64 * 5)), ingotCast(), MANYULLYN, false), "more than fits");
        helper.assertTrue(caster.accept(List.of(cobalt(1), ardite(1)), ingotCast(), MANYULLYN, true), "a good order");
        helper.assertTrue(caster.input().isEmpty(), "none of that put anything in");
        helper.succeed();
    }

    // ------------------------------------------------------------------ alloys must not block each other

    /**
     * Cobalt without its ardite sits in the store. Another alloy still gets its three tanks, and changing
     * back finds the cobalt where it was.
     */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void leftoversOfOneAlloyBlockNoOther(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        fill(caster, fluid(ForgeweaveFluids.COBALT), 1000);
        helper.assertTrue(pipe(helper).drain(5000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "manyullyn needs the cobalt");
        caster.pickAlloy(ROSE_GOLD);
        insert(helper, new ItemStack(Items.COPPER_INGOT, 4), new ItemStack(Items.GOLD_INGOT, 4));
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_ROSE_GOLD.get()), 8, "rose gold over a store of cobalt");
        helper.assertValueEqual(amount(caster, ForgeweaveFluids.COBALT), 1000, "mB of cobalt, untouched");

        caster.pickAlloy(MANYULLYN);
        insert(helper, ardite(6));
        run(caster);
        helper.assertValueEqual(count(caster.output(), manyullyn()), 6, "manyullyn out of the cobalt that waited");
        caster.pickAlloy(ROSE_GOLD);
        helper.assertValueEqual(pipe(helper).drain(5000, IFluidHandler.FluidAction.EXECUTE).getAmount(), 1000 - 6 * INGOT,
                "mB a pipe takes once no alloy at hand uses it");
        helper.succeed();
    }

    /** A full side buffer stops new batches and says so. A pipe that empties it is enough to go on. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void aFullSideBufferWaitsForAPipe(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        fill(caster, fluid(ForgeweaveFluids.COBALT), CasterBlockEntity.LEFTOVER_LIMIT);
        caster.pickAlloy(ROSE_GOLD);
        insert(helper, new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.GOLD_INGOT));
        run(caster);
        assertStatus(helper, caster, "leftovers_full");
        helper.assertTrue(caster.output().isEmpty(), "nothing starts");
        helper.assertValueEqual(pipe(helper).drain(5000, IFluidHandler.FluidAction.EXECUTE).getAmount(), 5000, "mB drained");
        helper.succeedWhen(() -> helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_ROSE_GOLD.get()), 2,
                "ingots, by its own scheduled ticks"));
    }

    /** The first order can't go on, and the second uses the same cobalt. Each must end up with what it paid for. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aStuckOrderKeepsItsMetalAndHoldsUpNobody(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        CastTarget hammer = CastTarget.of(ForgeweaveItems.CAST_HAMMER_HEAD.get());
        order(helper, caster, hammer, MANYULLYN, cobalt(8), ardite(8));
        do {
            caster.workTick();
        } while (caster.batch() != null);
        helper.assertTrue(amount(caster, ForgeweaveFluids.COBALT) > 0 && !caster.input().isEmpty(), "half the order has melted");
        for (int slot = 1; slot < caster.output().getContainerSize(); slot++) {
            caster.output().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        caster.output().setItem(0, ForgeweaveItems.INGOT_QUEENS_SLIME.toStack()); // no room for a hammer head

        order(helper, caster, ingotCast(), QUEENS_SLIME, cobalt(1), new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.MAGMA_CREAM));
        caster = reload(helper, CASTER);
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_QUEENS_SLIME.get()), 2, "the order behind is done");
        assertStatus(helper, caster, "output_full");
        helper.assertValueEqual(count(caster.input(), ForgeweaveItems.INGOT_COBALT.get()), 0, "cobalt ingots left, so it melted its own");

        caster.output().clearContent();
        run(caster);
        helper.assertTrue(caster.input().isEmpty(), "the first order has all it needs");
        helper.assertValueEqual(caster.output().countItem(ForgeweaveItems.PART_HAMMER_HEAD.get()), 1, "hammer heads");
        helper.succeed();
    }

    /** What is left can't become a hammer head any more, and would stay in the input for good. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anOrderSomeoneTookFromHandsBackTheRest(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, CastTarget.of(ForgeweaveItems.CAST_HAMMER_HEAD.get()), MANYULLYN, cobalt(8), ardite(8));
        for (int slot : caster.input().queue()) {
            if (caster.input().getItem(slot).is(ForgeweaveItems.INGOT_ARDITE.get())) {
                caster.input().removeItem(slot, 7);
            }
        }
        run(caster);
        helper.assertTrue(caster.input().isEmpty(), "nothing waits");
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_COBALT.get()), 8, "cobalt handed back");
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_ARDITE.get()), 1, "ardite handed back");
        helper.succeed();
    }

    /** A hopper with nothing but cobalt leaves a slot for the ardite. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void oneMetalCannotFillEverySlot(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        IItemHandler hopper = items(helper, CASTER, Direction.UP);
        for (int slot = 0; slot < hopper.getSlots(); slot++) {
            hopper.insertItem(slot, cobalt(64), false);
        }
        helper.assertValueEqual(count(caster.input(), ForgeweaveItems.INGOT_COBALT.get()), 8 * 64, "cobalt in eight slots");
        insert(helper, ardite(64));
        run(caster);
        helper.assertValueEqual(count(caster.output(), manyullyn()), 64, "ingots out of the ninth");
        helper.succeed();
    }

    // ------------------------------------------------------------------ nothing is lost and nothing is made

    /** Metal in = metal out + leftovers, whatever interrupts it: a reload, another core, a full output and a pickaxe. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void noInterruptionLosesOrMakesMetal(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        insert(helper, cobalt(40), ardite(40));
        int all = 40 * INGOT;
        for (int slot = 0; slot < 8; slot++) {
            caster.output().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        for (int step = 0; step < 400; step++) {
            caster.workTick();
            if (step % 37 == 0) {
                caster = reload(helper, CASTER);
            }
            if (step == 90) {
                SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
                caster = helper.getBlockEntity(CASTER, AlloyCasterBlockEntity.class);
            }
            assertMetal(helper, caster, all, "at step " + step);
        }
        run(caster);
        helper.assertValueEqual(count(caster.output(), manyullyn()), 40, "ingots, all of them");

        insert(helper, cobalt(40), ardite(40));
        run(caster);
        assertStatus(helper, caster, "output_full");
        helper.assertValueEqual(count(caster.output(), manyullyn()), 64, "ingots that fit the last slot");
        assertMetal(helper, caster, 2 * all, "with a full output");
        caster = reload(helper, CASTER);
        caster.output().setItem(0, ItemStack.EMPTY);
        steps(caster, 3);
        assertMetal(helper, caster, 2 * all, "with a new batch melting");
        helper.assertTrue(caster.batch() != null, "it goes on once there is room");

        int molten = caster.leftovers().getFluidAmount();
        helper.getLevel().destroyBlock(helper.absolutePos(CASTER), true);
        ItemStack block = helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem)
                .filter(stack -> stack.is(ForgeweaveItems.ALLOY_CASTER.get())).findFirst().orElseThrow();
        int ingots = dropped(helper, manyullyn()) * INGOT;
        AlloyCasterBlockEntity again = placeCaster(helper, CASTER, Direction.SOUTH);
        again.applyComponentsFromItemStack(block);
        helper.assertValueEqual(again.leftovers().getFluidAmount(), molten, "mB that stayed with the block");
        helper.assertValueEqual(ingots + dropped(helper, ForgeweaveItems.INGOT_COBALT.get()) * INGOT + held(again, ForgeweaveFluids.COBALT),
                2 * all, "mB of cobalt after a pickaxe");
        helper.assertValueEqual(ingots + dropped(helper, ForgeweaveItems.INGOT_ARDITE.get()) * INGOT + held(again, ForgeweaveFluids.ARDITE),
                2 * all, "mB of ardite after a pickaxe");
        helper.getEntities(EntityTypes.ITEM).forEach(ItemEntity::discard);
        helper.succeed();
    }

    /** The same items in the smeltery itself and in the Caster, on every core and by both doors. */
    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void itGivesExactlyWhatTheSmelteryWould(GameTestHelper helper) {
        List<List<ItemStack>> inputs = List.of(
                List.of(ForgeweaveItems.RAW_COBALT.toStack(4), ForgeweaveItems.RAW_ARDITE.toStack(4)),
                List.of(new ItemStack(Items.RAW_COPPER, 3), new ItemStack(Items.RAW_GOLD, 3)),
                List.of(new ItemStack(Items.RAW_IRON, 2), new ItemStack(Items.ROTTEN_FLESH, 5), new ItemStack(Items.CLAY_BALL, 2)));
        List<Identifier> alloys = List.of(MANYULLYN, ROSE_GOLD, PIG_IRON);
        for (Block tier : List.of(ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(),
                ForgeweaveBlocks.END_CORE.get(), ForgeweaveBlocks.DEEP_CORE.get())) {
            for (int index = 0; index < alloys.size(); index++) {
                List<ItemStack> items = inputs.get(index);
                Alloy alloy = CasterRecipes.of(helper.getLevel().registryAccess()).alloy(alloys.get(index));
                clear(helper);
                smeltery(helper, tier);
                SmelteryControllerBlockEntity core = core(helper);
                for (ItemStack stack : items) {
                    for (int item = 0; item < stack.getCount(); item++) {
                        helper.assertTrue(core.insertForMelting(stack.copyWithCount(1)).isEmpty(), "room in the smeltery");
                    }
                }
                for (int step = 0; step < 2000; step++) {
                    core.meltTick();
                }
                int expected = worth(core.tank(), alloy, 0);
                helper.assertTrue(expected > 0, "the smeltery melted something");

                for (boolean ordered : new boolean[] {false, true}) {
                    clear(helper);
                    AlloyCasterBlockEntity caster = smeltery(helper, tier);
                    caster.pickAlloy(alloy.id());
                    if (ordered) {
                        order(helper, caster, ingotCast(), alloy.id(), items.toArray(ItemStack[]::new));
                    } else {
                        insert(helper, items.stream().map(ItemStack::copy).toArray(ItemStack[]::new));
                    }
                    run(caster);
                    // What an order had too many of is in the output, still as the items it came as.
                    Item cast = CasterRecipes.of(helper.getLevel().registryAccess())
                            .casting(ingotCast(), alloy.product()).result().getItem();
                    int waiting = 0;
                    for (ItemStack stack : Stream.concat(caster.input().getItems().stream(), caster.output().getItems().stream()).toList()) {
                        if (!stack.isEmpty() && !stack.is(cast)) {
                            waiting += SmelteryControllerBlockEntity.meltAmount(CasterRecipes.of(helper.getLevel().registryAccess())
                                    .melting(stack), core.core().yieldMultiplier()) * stack.getCount() * metalWorth(alloy);
                        }
                    }
                    int ingots = count(caster.output(), cast) * INGOT;
                    helper.assertTrue(ingots > 0, "the Caster made something");
                    helper.assertValueEqual(worth(caster.leftovers(), alloy, ingots) + waiting, expected,
                            "worth of " + alloy.id() + " on " + tier);
                }
            }
        }
        helper.succeed();
    }

    /**
     * What {@code tank} and {@code alloyed} mB of alloy are worth, counted as the metal that went in. A mix
     * may give less than it takes, so every mB counts as much as its side of the recipe is smaller.
     */
    private static int worth(SmelteryTank tank, Alloy alloy, int alloyed) {
        int metal = 0;
        for (FluidStack fluid : tank.fluids()) {
            if (fluid.is(alloy.product())) {
                alloyed += fluid.getAmount();
            } else {
                metal += fluid.getAmount();
            }
        }
        return metal * metalWorth(alloy) + alloyed * alloy.recipe().inputVolume();
    }

    private static int metalWorth(Alloy alloy) {
        return alloy.recipe().result().getAmount();
    }

    // ------------------------------------------------------------------ what is on offer

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void onlyAlloysItCanMakeAreOnOffer(GameTestHelper helper) {
        CasterRecipes recipes = CasterRecipes.of(helper.getLevel().registryAccess());
        List<Alloy> alloys = recipes.alloys();
        helper.assertTrue(alloys.size() > 25, "most of the shipped alloys are there, got " + alloys.size());
        for (Alloy alloy : alloys) {
            helper.assertTrue(alloy.recipe().inputs().size() <= Alloy.TANKS, alloy.id() + " fits three tanks");
        }
        for (String missing : List.of("obsidian", "osmiridium", "alumite", "vibranium_allthemodium_alloy")) {
            helper.assertTrue(recipes.alloy(alloy(missing)) == null, missing + " has a fluid no item here melts into");
        }
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        Identifier hepatizon = alloy("hepatizon");
        helper.assertTrue(caster.pickAlloy(hepatizon), "hepatizon is on offer");
        try {
            ForgeweaveConfig.MODERN_MATERIALS.set(false);
            CasterRecipes now = CasterRecipes.of(helper.getLevel().registryAccess());
            helper.assertTrue(now.alloy(hepatizon) == null && now.alloy(MANYULLYN) != null, "its group is switched off");
            helper.assertFalse(caster.pickAlloy(hepatizon), "so nobody can pick it");
            helper.assertFalse(caster.pickedAlloy().id().equals(hepatizon), "and the Caster shows another");
        } finally {
            ForgeweaveConfig.MODERN_MATERIALS.set(true);
        }
        helper.assertValueEqual(caster.pickedAlloy().id(), hepatizon, "the pick once the group is back");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theSearedCastersToggleSwitchesItOff(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        insert(helper, cobalt(9), ardite(9));
        steps(caster, 5);
        helper.assertTrue(caster.batch() != null, "a batch is melting");
        try {
            ForgeweaveConfig.SEARED_CASTER.set(false);
            steps(caster, 20);
            assertStatus(helper, caster, "disabled");
            helper.assertFalse(caster.canTake(cobalt(1), CastTarget.DEFAULT), "nothing goes in");
            helper.assertValueEqual(count(caster.input(), ForgeweaveItems.INGOT_COBALT.get()), 9, "cobalt, the batch included");
            helper.assertValueEqual(count(caster.input(), ForgeweaveItems.INGOT_ARDITE.get()), 9, "ardite, the batch included");
        } finally {
            ForgeweaveConfig.SEARED_CASTER.set(true);
        }
        run(caster);
        helper.assertValueEqual(count(caster.output(), manyullyn()), 9, "ingots once it is on again");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theArrowsGoThroughTheAlloys(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        AlloyCasterMenu menu = (AlloyCasterMenu) caster.createMenu(1, player.getInventory(), player);
        List<Alloy> alloys = CasterRecipes.of(helper.getLevel().registryAccess()).alloys();
        for (int step = 1; step <= alloys.size(); step++) {
            Alloy before = caster.pickedAlloy();
            menu.clickMenuButton(player, AlloyCasterMenu.NEXT_ALLOY_BUTTON);
            helper.assertFalse(caster.pickedAlloy().equals(before), "another alloy at step " + step);
        }
        helper.assertValueEqual(caster.pickedAlloy().id(), MANYULLYN, "the pick after a full round");
        menu.clickMenuButton(player, AlloyCasterMenu.PREVIOUS_ALLOY_BUTTON);
        menu.clickMenuButton(player, AlloyCasterMenu.NEXT_ALLOY_BUTTON);
        helper.assertValueEqual(caster.pickedAlloy().id(), MANYULLYN, "the pick after one back and one forth");
        helper.succeed();
    }

    // ------------------------------------------------------------------ where the heat comes from

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void itMeltsOnAFurnacesFuel(GameTestHelper helper) {
        SearedFurnaceGameTests.buildFurnace(helper, 3, 3, 1);
        AlloyCasterBlockEntity caster = placeCaster(helper, CASTER, Direction.SOUTH);
        helper.assertTrue(SearedFurnaceGameTests.placeController(helper).isFormed(), "the furnace stands with it in the wall");
        SearedTankBlockEntity tank = helper.getBlockEntity(SearedFurnaceGameTests.TANK_POS, SearedTankBlockEntity.class);
        tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        insert(helper, ForgeweaveItems.RAW_COBALT.toStack(2), ForgeweaveItems.RAW_ARDITE.toStack(2));
        run(caster);
        helper.assertValueEqual(count(caster.output(), manyullyn()), 3, "ingots at a furnace's 1.5x");
        helper.assertTrue(tank.tank().getFluidAmount() < SearedTankBlockEntity.CAPACITY, "and it burned lava");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void itMeltsOnEnergy(GameTestHelper helper) {
        SmelteryControllerBlockEntity core = EnergizedTankGameTests.energizedSmeltery(helper, Fluids.LAVA, EnergizedTankGameTests.FULL);
        AlloyCasterBlockEntity caster = placeCaster(helper, new BlockPos(1, 2, 2), Direction.SOUTH);
        core.updateStructure();
        order(helper, caster, ingotCast(), MANYULLYN, cobalt(1), ardite(1));
        run(caster);
        helper.assertValueEqual(count(caster.output(), manyullyn()), 1, "ingots on energy alone");
        helper.assertTrue(EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A).buffer().getEnergyStored()
                < EnergizedTankGameTests.FULL, "and it paid for them");
        helper.succeed();
    }

    /** The wall stays whole, as with a seared Caster, but there is nothing to melt on. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aReservoirHasNoHeatForIt(GameTestHelper helper) {
        SearedReservoirGameTests.buildReservoir(helper, 3, 3, 1);
        AlloyCasterBlockEntity caster = placeCaster(helper, CASTER, Direction.SOUTH);
        helper.assertTrue(SearedReservoirGameTests.placeController(helper).isFormed(), "the reservoir stands with it in the wall");
        run(caster);
        assertStatus(helper, caster, "no_heat");
        helper.assertFalse(caster.canTake(cobalt(1), CastTarget.DEFAULT), "it takes no items it could never melt");
        helper.assertFalse(caster.accept(List.of(cobalt(1), ardite(1)), ingotCast(), MANYULLYN, false), "and no orders");
        helper.succeed();
    }

    // ------------------------------------------------------------------ what the block shows

    /** The windows and the mould show the real fluids, and a whole batch takes a handful of packets. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theFrontShowsTheFluidsInFewSteps(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        insert(helper, cobalt(9), ardite(9));
        List<AlloyLook> looks = new ArrayList<>(List.of(caster.look()));
        int steps = 0;
        do {
            caster.workTick();
            steps++;
            if (!looks.getLast().equals(caster.look())) {
                looks.add(caster.look());
            }
        } while (caster.batch() != null);
        AlloyLook last = looks.get(looks.size() - 2);
        helper.assertValueEqual(last.windows().get(0).fluid(), fluid(ForgeweaveFluids.COBALT), "fluid on the left");
        helper.assertValueEqual(last.windows().get(1).fluid(), fluid(ForgeweaveFluids.ARDITE), "fluid on the right");
        helper.assertValueEqual(last.mould(), fluid(ForgeweaveFluids.MANYULLYN), "fluid in the mould");
        helper.assertTrue(looks.size() <= 12 && steps > 3 * looks.size(), looks.size() + " changes in " + steps + " steps");

        CompoundTag sent = caster.getUpdateTag(helper.getLevel().registryAccess());
        helper.assertValueEqual(sent.keySet().size(), 1, "things a client is told");
        helper.assertValueEqual(AlloyLook.load(sent.getCompoundOrEmpty(AlloyCasterBlockEntity.TAG_LOOK)), caster.look(), "look of the block");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    @SuppressWarnings("removal")
    public static void aFinishedAlloyGrantsMixedInside(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(Vec3.atCenterOf(BEFORE_CASTER)));
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        insert(helper, cobalt(1), ardite(1));
        run(caster);
        helper.assertTrue(AdvancementGameTests.isGranted(helper, player, "smeltery/alloy_caster"), "a finished alloy must grant it");
        helper.assertFalse(AdvancementGameTests.isGranted(helper, player, "smeltery/caster"), "the seared Caster's own needs one");
        helper.succeed();
    }

    // ------------------------------------------------------------------ pipes and hoppers

    /** A pipe tries a move by making it and taking it back, so an aborted one must leave no trace at all. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAbortedTransactionLeavesNoTraceInAnAlloyCaster(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        // An order for a cast that takes two melts, so its metal is reserved while its ingots wait.
        order(helper, caster, CastTarget.BASIN, MANYULLYN, cobalt(9), ardite(9));
        do {
            caster.workTick();
        } while (caster.batch() != null);
        helper.assertTrue(!caster.input().isEmpty() && amount(caster, ForgeweaveFluids.COBALT) > 0, "half the order has melted");
        helper.assertTrue(caster.saveWithoutMetadata(helper.getLevel().registryAccess()).contains("reserved"), "and is set aside for the rest");
        insert(helper, cobalt(3), ardite(5));
        caster.output().setItem(4, ForgeweaveItems.INGOT_MANYULLYN.toStack(10));
        fill(caster, fluid(ForgeweaveFluids.IRON), 100);
        BlockPos at = helper.absolutePos(CASTER);
        helper.getLevel().getBlockTicks().clearArea(new BoundingBox(at));
        CompoundTag before = caster.saveWithoutMetadata(helper.getLevel().registryAccess());
        AlloyLook look = caster.look();
        int cobalt = count(caster.input(), ForgeweaveItems.INGOT_COBALT.get());
        int metal = caster.leftovers().getFluidAmount();
        ResourceHandler<ItemResource> items = helper.getLevel().getCapability(Capabilities.Item.BLOCK, at, null);
        ResourceHandler<FluidResource> fluids = helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, at, null);
        ItemResource ingot = ItemResource.of(ForgeweaveItems.INGOT_COBALT.get());
        ItemResource made = ItemResource.of(manyullyn());
        FluidResource iron = FluidResource.of(fluid(ForgeweaveFluids.IRON));
        try (Transaction outer = Transaction.openRoot()) {
            helper.assertValueEqual(items.insert(ingot, 80, outer), 80, "cobalt taken in the transaction");
            helper.assertValueEqual(items.extract(made, 4, outer), 4, "ingots given");
            helper.assertValueEqual(fluids.extract(FluidResource.of(fluid(ForgeweaveFluids.COBALT)), 1000, outer), 0, "mB out of the tanks");
            try (Transaction inner = Transaction.open(outer)) {
                helper.assertValueEqual(items.extract(made, 64, inner), 6, "the other ingots");
                helper.assertValueEqual(fluids.extract(iron, 1000, inner), 100, "mB drained");
            }
            helper.assertValueEqual(count(caster.output(), manyullyn()), 6, "ingots after the inner abort");
            helper.assertValueEqual(caster.leftovers().getFluidAmount(), metal, "mB after the inner abort");
        }
        helper.assertValueEqual(caster.saveWithoutMetadata(helper.getLevel().registryAccess()), before, "contents after the abort");
        helper.assertValueEqual(caster.look(), look, "what the front shows after the abort");
        helper.assertFalse(helper.getLevel().getBlockTicks().hasScheduledTick(at, ForgeweaveBlocks.ALLOY_CASTER.get()),
                "an aborted transaction wakes the Caster");

        try (Transaction transaction = Transaction.openRoot()) {
            items.insert(ingot, 80, transaction);
            items.extract(made, 4, transaction);
            fluids.extract(iron, 30, transaction);
            transaction.commit();
        }
        helper.assertValueEqual(count(caster.input(), ForgeweaveItems.INGOT_COBALT.get()), cobalt + 80, "cobalt after the commit");
        helper.assertValueEqual(count(caster.output(), manyullyn()), 6, "ingots after the commit");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), metal - 30, "mB after the commit");
        helper.assertTrue(helper.getLevel().getBlockTicks().hasScheduledTick(at, ForgeweaveBlocks.ALLOY_CASTER.get()),
                "a committed one doesn't wake it");
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.MANYULLYN_BLOCK.get()), 1, "blocks for the order that was half done");
        helper.assertValueEqual(count(caster.output(), manyullyn()), 6 + 5, "ingots from the ardite that came in after it");
        helper.succeed();
    }

    /** Vanilla's own hoppers go through the item capability too. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void hoppersFeedAndEmptyAnAlloyCasterWithoutLosingAnything(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        caster.sides().setPushes(false);
        helper.setBlock(CASTER.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity above = helper.getBlockEntity(CASTER.above(), HopperBlockEntity.class);
        above.setItem(0, cobalt(4));
        above.setItem(1, ardite(4));
        helper.setBlock(CASTER.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.SOUTH));
        HopperBlockEntity below = helper.getBlockEntity(CASTER.below(), HopperBlockEntity.class);
        helper.succeedWhen(() -> {
            run(caster); // melting takes longer than the test, so don't wait for its own ticks
            helper.assertValueEqual(below.countItem(manyullyn()), 4, "ingots in the hopper below");
            helper.assertTrue(above.isEmpty() && caster.input().isEmpty() && caster.output().isEmpty() && caster.batch() == null
                    && caster.leftovers().fluids().isEmpty(), "nothing left inside");
        });
    }

    // ------------------------------------------------------------------ rigs

    /** A formed 3x3x1 smeltery full of lava, its Caster set to manyullyn ingots. */
    static AlloyCasterBlockEntity smeltery(GameTestHelper helper, Block core) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 1);
        AlloyCasterBlockEntity caster = placeCaster(helper, CASTER, Direction.SOUTH);
        lightUp(helper, core);
        return caster;
    }

    static AlloyCasterBlockEntity placeCaster(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, ForgeweaveBlocks.ALLOY_CASTER.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, facing));
        AlloyCasterBlockEntity caster = helper.getBlockEntity(pos, AlloyCasterBlockEntity.class);
        helper.assertTrue(caster.pickAlloy(MANYULLYN), "manyullyn is on offer");
        return caster;
    }

    /** Puts everything in through the top, like a hopper that has it all. */
    private static void insert(GameTestHelper helper, ItemStack... stacks) {
        IItemHandler hopper = items(helper, CASTER, Direction.UP);
        for (ItemStack stack : stacks) {
            ItemStack left = stack.copy();
            for (int slot = 0; slot < hopper.getSlots(); slot++) {
                left = hopper.insertItem(slot, left, false);
            }
            helper.assertTrue(left.isEmpty(), "expected room for " + stack);
        }
    }

    private static void order(GameTestHelper helper, AlloyCasterBlockEntity caster, CastTarget target, Identifier alloy,
            ItemStack... stacks) {
        helper.assertTrue(caster.accept(List.of(stacks), target, alloy, false), "expected it to take " + Arrays.toString(stacks));
    }

    private static void fill(AlloyCasterBlockEntity caster, Fluid fluid, int amount) {
        caster.leftovers().fill(new FluidStack(fluid, amount), IFluidHandler.FluidAction.EXECUTE);
    }

    private static IFluidHandler pipe(GameTestHelper helper) {
        return IFluidHandler.of(helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, helper.absolutePos(CASTER), Direction.DOWN));
    }

    // ------------------------------------------------------------------ reading it

    private static Identifier alloy(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static Fluid fluid(ForgeweaveFluids.MoltenMetal metal) {
        return metal.still().get();
    }

    static ItemStack cobalt(int count) {
        return ForgeweaveItems.INGOT_COBALT.toStack(count);
    }

    static ItemStack ardite(int count) {
        return ForgeweaveItems.INGOT_ARDITE.toStack(count);
    }

    /** Not a constant: the class loads before the items are registered. */
    static CastTarget ingotCast() {
        return CastTarget.of(ForgeweaveItems.CAST_INGOT.get());
    }

    private static Item manyullyn() {
        return ForgeweaveItems.INGOT_MANYULLYN.get();
    }

    private static int amount(AlloyCasterBlockEntity caster, ForgeweaveFluids.MoltenMetal metal) {
        return caster.leftovers().fluids().stream().filter(held -> held.is(fluid(metal))).mapToInt(FluidStack::getAmount).sum();
    }

    /** The mB of cobalt or ardite inside, molten manyullyn included. */
    private static int held(AlloyCasterBlockEntity caster, ForgeweaveFluids.MoltenMetal metal) {
        return amount(caster, metal) + amount(caster, ForgeweaveFluids.MANYULLYN);
    }

    /** Checks that all the cobalt and all the ardite are still there, in whatever shape. */
    private static void assertMetal(GameTestHelper helper, AlloyCasterBlockEntity caster, int expected, String when) {
        int alloyed = count(caster.output(), manyullyn()) * INGOT;
        helper.assertValueEqual(alloyed + ingots(caster, ForgeweaveItems.INGOT_COBALT.get()) * INGOT + held(caster, ForgeweaveFluids.COBALT),
                expected, "mB of cobalt " + when);
        helper.assertValueEqual(alloyed + ingots(caster, ForgeweaveItems.INGOT_ARDITE.get()) * INGOT + held(caster, ForgeweaveFluids.ARDITE),
                expected, "mB of ardite " + when);
    }

    /** Waiting and melting. */
    private static int ingots(AlloyCasterBlockEntity caster, Item item) {
        int melting = caster.batch() == null || caster.batch().isMolten() ? 0 : caster.batch().parts().stream()
                .filter(part -> part.item().is(item)).mapToInt(part -> part.count()).sum();
        return count(caster.input(), item) + melting;
    }
}
