package dev.gkissel.forgeweave.gametest;

import io.netty.buffer.Unpooled;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.block.EnergizedHeat;
import dev.gkissel.forgeweave.block.EnergizedTankBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlock;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.block.SearedFurnaceBlockEntity;
import dev.gkissel.forgeweave.block.SearedReservoirBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryTank;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.CastItem;
import dev.gkissel.forgeweave.item.ClayCastItem;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.CasterCastsPayload;
import dev.gkissel.forgeweave.menu.EnergizedTankMenu;
import dev.gkissel.forgeweave.menu.SearedCasterMenu;
import dev.gkissel.forgeweave.menu.SelectCastPayload;

/**
 * The seared Caster (issue #986) in real multiblocks: what it yields, what it burns, and that nothing
 * is lost or copied when something interrupts it.
 *
 * <p>Like the melt tests, these call {@link SearedCasterBlockEntity#workTick()} themselves instead of
 * sampling the scheduler. The ones about sleeping and waking are the exception.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SearedCasterGameTests {
    /** In the +Z wall of a 3x3x1 smeltery: nine slots. */
    static final BlockPos CASTER = new BlockPos(2, 2, 4);
    static final BlockPos SECOND = new BlockPos(3, 2, 4);
    static final BlockPos BEFORE_CASTER = CASTER.south();
    /** A wall block nobody needs until it is gone. */
    static final BlockPos LOOSE_BRICK = new BlockPos(4, 2, 2);

    static final int RAW_IRON_STANDARD = 216;
    static final int INGOT = 144;
    /** A 1300 degree sample at the default cost, per melt tick. */
    private static final int LAVA_COST = 130;
    private static final int MANY_STEPS = 20_000;

    // ------------------------------------------------------------------ where it fits

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void allThreeMultiblocksTakeACaster(GameTestHelper helper) {
        SearedCasterBlockEntity inSmeltery = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        helper.assertTrue(inSmeltery.view().canUseInput() && inSmeltery.view().canUseTank(),
                "a smeltery has both heat and a tank");

        clear(helper);
        SearedFurnaceBlockEntity furnace = furnace(helper);
        helper.assertTrue(furnace.isFormed(), "a furnace wall must take a Caster: " + furnace.lastResult().getString());
        helper.setBlock(new BlockPos(1, 2, 2), ForgeweaveBlocks.SEARED_DRAIN.get());
        furnace.updateStructure();
        helper.assertFalse(furnace.isFormed(), "a furnace wall still refuses a drain");

        clear(helper);
        SearedReservoirBlockEntity reservoir = reservoir(helper);
        helper.assertTrue(reservoir.isFormed(), "a reservoir wall must take a Caster: " + reservoir.lastResult().getString());
        helper.succeed();
    }

    // ------------------------------------------------------------------ yield, size and cost

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theYieldMatchesTheCoreAtEveryTier(GameTestHelper helper) {
        Block[] cores = {ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(),
                ForgeweaveBlocks.END_CORE.get(), ForgeweaveBlocks.DEEP_CORE.get()};
        for (int tier = 0; tier < cores.length; tier++) {
            clear(helper);
            SearedCasterBlockEntity caster = smeltery(helper, cores[tier]);
            order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
            run(caster);
            helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3 + tier,
                    "ingots from 2 raw iron in tier " + tier);
            helper.assertValueEqual(caster.leftovers().getFluidAmount(), 0, "nothing left over in tier " + tier);
        }
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void ninetySlotsCastNinetyInOneCycle(GameTestHelper helper) {
        SearedCasterBlockEntity caster = bigSmeltery(helper);
        order(helper, caster, new ItemStack(Items.RAW_IRON, 64), CastTarget.DEFAULT);
        caster.workTick();
        helper.assertValueEqual(caster.batch().count(), 60, "raw iron needed for 90 ingots at 1.5x");
        runBatch(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 90, "ingots from one cycle");
        helper.assertValueEqual(count(caster.input(), Items.RAW_IRON), 4, "raw iron still waiting");
        helper.succeed();
    }

    /** The counter is per batch, so sixty items take the same number of steps and the same fuel as one. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aBigBatchTakesNoMoreStepsThanASmallOne(GameTestHelper helper) {
        int[] steps = new int[2];
        int[] burned = new int[2];
        int[] sizes = {1, 60};
        for (int run = 0; run < 2; run++) {
            clear(helper);
            SearedCasterBlockEntity caster = bigSmeltery(helper);
            order(helper, caster, new ItemStack(Items.RAW_IRON, sizes[run]), CastTarget.DEFAULT);
            caster.workTick();
            helper.assertValueEqual(caster.batch().count(), sizes[run], "batch size");
            steps[run] = 1 + runBatch(caster);
            burned[run] = burnTicks(helper);
        }
        helper.assertValueEqual(steps[1], steps[0], "steps for 60 items against 1");
        helper.assertValueEqual(burned[1], burned[0], "burn ticks for 60 items against 1");
        helper.assertValueEqual(burned[0], steps[0], "one burn tick per working step");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void twoCastersBurnTwiceTheFuel(GameTestHelper helper) {
        SearedCasterBlockEntity one = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, one, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        run(one);
        int alone = burnTicks(helper);

        clear(helper);
        SearedCasterBlockEntity[] both = twoCasters(helper);
        for (SearedCasterBlockEntity caster : both) {
            order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        }
        run(both);
        helper.assertTrue(alone > 0, "a melt has to burn something");
        helper.assertValueEqual(burnTicks(helper), 2 * alone, "burn ticks of two Casters");
        helper.assertValueEqual(ingots(both), 6, "ingots from both");
        helper.succeed();
    }

    /** 50 mB are 100 steps and the last 25 mB are 13 more, however many Casters ask for them. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFuelTankRunningDryMeltsNothingForFree(GameTestHelper helper) {
        SearedCasterBlockEntity[] both = twoCasters(helper);
        wallTank(helper).drain(SearedTankBlockEntity.CAPACITY - 75, IFluidHandler.FluidAction.EXECUTE);
        for (SearedCasterBlockEntity caster : both) {
            order(helper, caster, new ItemStack(Items.RAW_IRON, 9), CastTarget.DEFAULT);
        }
        int worked = 0;
        for (int step = 0; step < 300; step++) {
            for (SearedCasterBlockEntity caster : both) {
                int before = caster.batch() == null ? 0 : caster.batch().progress();
                caster.workTick();
                worked += caster.batch() != null && caster.batch().progress() > before ? 1 : 0;
            }
        }
        helper.assertValueEqual(worked, 113, "working steps that 75 mB of lava pay for");
        helper.assertTrue(wallTank(helper).isEmpty(), "lava left");
        assertStatus(helper, both[0], "no_fuel");
        helper.assertValueEqual(rawIronInside(both), 18, "raw iron still in the Casters");
        helper.succeed();
    }

    /** Nobody pulls a lever for a Caster, so whoever stands near it when a cast is done gets the advancement. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    @SuppressWarnings("removal")
    public static void aFinishedCastGrantsHandsOffToWhoeverIsNear(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(Vec3.atCenterOf(BEFORE_CASTER)));
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        caster.workTick();
        helper.assertFalse(AdvancementGameTests.isGranted(helper, player, "smeltery/caster"), "nothing is cast yet");
        run(caster);
        helper.assertTrue(AdvancementGameTests.isGranted(helper, player, "smeltery/caster"), "a finished cast must grant it");
        helper.succeed();
    }

    // ------------------------------------------------------------------ casts and targets

    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void everyCastIsBuiltInAndCasts(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        CasterRecipes recipes = CasterRecipes.of(helper.getLevel().registryAccess());
        helper.assertValueEqual(caster.selectedCast(), AlloyCasterGameTests.ingotCast(), "the cast a new Caster starts on");
        for (CastTarget cast : caster.casts()) {
            CastingRecipe recipe = helper.getLevel().registryAccess().lookupOrThrow(CastingRecipe.REGISTRY).stream()
                    .filter(CasterRecipes::isAllowed).filter(row -> recipes.casting(cast, row.fluid().orElseThrow()) == row).findFirst().orElse(null);
            helper.assertTrue(recipe != null, "some recipe uses it: " + cast.key());
            helper.assertTrue(caster.selectCast(cast) && caster.hasCast(cast) && caster.selectedCast().equals(cast), "selected: " + cast.key());
            caster.leftovers().fill(new FluidStack(recipe.fluid().orElseThrow(), recipe.amount()), IFluidHandler.FluidAction.EXECUTE);
            run(caster);
            helper.assertValueEqual(count(caster.output(), recipe.result().getItem()), recipe.result().getCount(), "made with " + cast.key());
            helper.assertTrue(caster.leftovers().fluids().isEmpty(), "all of the metal went in: " + cast.key());
            caster.output().clearContent();
        }
        helper.succeed();
    }

    /** Ingot, nugget, basin, plate, gear, gem, then tool parts, then armor and the rest. Nothing that breaks. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theCastsComeInAFixedOrder(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        List<String> keys = caster.casts().stream().map(CastTarget::key).toList();
        helper.assertValueEqual(keys.subList(0, 7), List.of("forgeweave:cast_ingot", "forgeweave:cast_nugget", "basin",
                "forgeweave:cast_plate", "forgeweave:cast_gear", "forgeweave:cast_gem", "forgeweave:cast_pickaxe_head"), "the first casts");
        helper.assertTrue(keys.indexOf("forgeweave:cast_large_plate") < keys.indexOf("forgeweave:cast_plating_helmet"),
                "tool parts come before armor");
        List<String> gold = BuiltInRegistries.ITEM.stream().filter(CastItem.class::isInstance)
                .filter(item -> !ClayCastItem.is(new ItemStack(item))).map(item -> CastTarget.of(item).key()).toList();
        helper.assertTrue(keys.containsAll(gold), "every gold cast is there: " + gold);
        helper.assertValueEqual(keys.stream().distinct().count(), (long) keys.size(), "each cast once");
        ForgeweaveItems.CLAY_CASTS.forEach((name, cast) ->
                helper.assertFalse(keys.contains(CastTarget.of(cast.get()).key()), "a clay cast breaks, so it stays out: " + name));
        helper.assertTrue(caster.casts() == caster.casts(), "the list isn't made anew each time");
        helper.succeed();
    }

    /** A server can switch off a tool family, and its casts go with it. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anOrderForACastNobodyUsesSaysSoAndHoldsUpNothingBehindIt(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        CastTarget hammer = CastTarget.of(ForgeweaveItems.CAST_HAMMER_HEAD.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 6), hammer);
        order(helper, caster, new ItemStack(Items.RAW_GOLD, 2), CastTarget.DEFAULT);
        caster.selectCast(hammer);
        try {
            ForgeweaveConfig.HARVEST_TOOLS.set(false);
            helper.assertFalse(caster.hasCast(hammer) || caster.casts().contains(hammer), "the cast is gone");
            helper.assertValueEqual(caster.selectedCast(), AlloyCasterGameTests.ingotCast(), "the selection falls back to ingots");
            helper.assertFalse(caster.canTake(new ItemStack(Items.RAW_IRON), hammer), "no more orders for it");
            run(caster);
            helper.assertValueEqual(count(caster.output(), Items.GOLD_INGOT), 3, "gold behind the order that can't run");
            helper.assertValueEqual(count(caster.input(), Items.RAW_IRON), 6, "raw iron waiting for its cast");
            assertStatus(helper, caster, "unused_cast");
        } finally {
            ForgeweaveConfig.HARVEST_TOOLS.set(true);
        }
        helper.assertValueEqual(caster.selectedCast(), hammer, "the player's own selection was only set aside");
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.PART_HAMMER_HEAD.get()), 1, "hammer heads once the cast is back");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFixedOrderAndTheSelectionLeaveEachOtherAlone(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 4), nuggetCast());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 4), CastTarget.DEFAULT);
        helper.assertValueEqual(caster.input().queue().size(), 2, "stacks: other targets never merge");

        caster.selectCast(CastTarget.BASIN);
        caster = reload(helper, CASTER);
        helper.assertValueEqual(caster.selectedCast(), CastTarget.BASIN, "selected after a reload");
        int fixed = caster.input().queue().getFirst();
        helper.assertValueEqual(caster.input().target(fixed), nuggetCast(), "what the order asks for");
        caster.selectCast(AlloyCasterGameTests.ingotCast());
        caster.workTick();
        helper.assertValueEqual(caster.view().active(), nuggetCast(), "the cast in use");
        helper.assertValueEqual(caster.view().selected(), AlloyCasterGameTests.ingotCast(), "the selection while the order runs");
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_NUGGET), 54, "nuggets, the order's surplus included");
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 6, "ingots");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), 0, "leftover iron");
        helper.assertValueEqual(caster.selectedCast(), AlloyCasterGameTests.ingotCast(), "the selection afterwards");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theSelectionIsSavedByItsIdAndOutlivesItsMod(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        caster.selectCast(nuggetCast());
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag saved = caster.saveWithFullMetadata(registries);
        helper.assertValueEqual(saved.getStringOr("cast", ""), "forgeweave:cast_nugget", "saved");
        helper.assertValueEqual(SearedCasterGameTests.<SearedCasterBlockEntity>reload(helper, CASTER).selectedCast(), nuggetCast(), "selected after a reload");

        saved.putString("cast", "goneaway:cast_widget");
        GameTestCompat.load(caster, saved, registries);
        helper.assertValueEqual(caster.selectedCast(), AlloyCasterGameTests.ingotCast(), "selected when the cast's mod is gone");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theBasinCastsBlocks(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        helper.assertTrue(caster.selectCast(CastTarget.BASIN), "the basin can be selected like any cast");
        order(helper, caster, new ItemStack(Items.RAW_IRON, 6), CastTarget.DEFAULT);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_BLOCK), 1, "9 ingots' worth in the basin");
        helper.succeed();
    }

    // ------------------------------------------------------------------ the door for automation

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anOrderIsTakenWholeOrNotAtAll(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        List<ItemStack> order = List.of(new ItemStack(Items.RAW_IRON, 64), new ItemStack(Items.RAW_GOLD, 64));
        helper.assertTrue(caster.accept(order, CastTarget.DEFAULT, true), "there is room for both");
        helper.assertTrue(caster.input().isEmpty(), "a simulated order moves nothing");
        helper.assertFalse(caster.accept(order, CastTarget.of(ForgeweaveItems.CAST_GEM.get()), false),
                "neither metal has a recipe for the gem cast");
        helper.assertFalse(caster.accept(List.of(new ItemStack(Items.RAW_IRON), new ItemStack(Items.STICK)),
                CastTarget.DEFAULT, false), "a stick doesn't melt");
        helper.assertTrue(caster.input().isEmpty(), "a refused order moves nothing");

        order(helper, caster, new ItemStack(Items.RAW_COPPER, 64 * 8), CastTarget.DEFAULT);
        helper.assertFalse(caster.accept(order, CastTarget.DEFAULT, false), "one free slot can't hold both stacks");
        helper.assertValueEqual(count(caster.input(), Items.RAW_IRON), 0, "raw iron after the refusal");
        helper.assertTrue(caster.accept(order.subList(0, 1), CastTarget.DEFAULT, false), "one stack does fit");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void hoppersReachTheInputAndTheOutputButNotTheCasts(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        IItemHandler above = items(helper, CASTER, Direction.UP);
        IItemHandler below = items(helper, CASTER, Direction.DOWN);
        for (IItemHandler items : List.of(above, below)) {
            for (int slot = 0; slot < items.getSlots(); slot++) {
                helper.assertValueEqual(items.insertItem(slot, ForgeweaveItems.CAST_PICKAXE_HEAD.toStack(), false).getCount(), 1,
                        "a cast handed back by slot " + slot);
                helper.assertFalse(items.getStackInSlot(slot).is(ForgeweaveItems.CAST_INGOT.get()), "a cast in view");
            }
        }
        helper.assertValueEqual(above.insertItem(0, new ItemStack(Items.RAW_IRON, 2), false).getCount(), 0, "rest");
        helper.assertTrue(above.extractItem(0, 64, false).isEmpty(), "the input gives nothing back");
        helper.assertValueEqual(comparator(helper), 0, "comparator with an empty output");
        run(caster);
        helper.assertTrue(comparator(helper) > 0, "the comparator follows the output");
        helper.assertValueEqual(below.extractItem(0, 64, false).getCount(), 3, "ingots pulled out");
        helper.assertTrue(caster.output().isEmpty(), "the output once it was emptied");
        helper.succeed();
    }

    // ------------------------------------------------------------------ nothing lost, nothing copied

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aBrokenWallPausesTheBatchAndARepairFinishesIt(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        SmelteryControllerBlockEntity core = core(helper);
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        steps(caster, 10);
        int progress = caster.batch().progress();

        helper.setBlock(LOOSE_BRICK, Blocks.AIR);
        core.updateStructure();
        helper.assertFalse(core.isFormed(), "the smeltery is open");
        steps(caster, 10);
        assertStatus(helper, caster, "no_structure");
        helper.assertValueEqual(caster.batch().progress(), progress, "progress while the wall is open");
        helper.assertValueEqual(caster.batch().count(), 2, "items in the paused batch");

        helper.setBlock(LOOSE_BRICK, ForgeweaveBlocks.SEARED_BRICKS.get());
        core.updateStructure();
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots after the repair");
        helper.succeed();
    }

    /** The batch melts at the yield of the core standing when it finishes, like an item in the core's own grid. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aNewCoreMidBatchKeepsTheItems(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        steps(caster, 10);
        int progress = caster.batch().progress();

        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
        caster = helper.getBlockEntity(CASTER, SearedCasterBlockEntity.class);
        helper.assertValueEqual(caster.batch().count(), 2, "items after the core changed");
        helper.assertValueEqual(caster.batch().progress(), progress, "progress after the core changed");
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 4, "ingots at the Nether Core's 2x");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), 0, "leftover iron");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aReloadMidBatchChangesNothing(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 9), CastTarget.DEFAULT);
        steps(caster, 10);
        int progress = caster.batch().progress();
        int count = caster.batch().count();

        caster = reload(helper, CASTER);
        helper.assertValueEqual(caster.batch().progress(), progress, "progress after a reload");
        helper.assertValueEqual(caster.batch().count(), count, "items after a reload");
        run(caster);
        helper.assertValueEqual(iron(caster), 9 * RAW_IRON_STANDARD, "mB of iron after a reload");
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 13, "ingots after a reload");
        helper.succeed();
    }

    /** The items come out, and the metal that was already molten stays with the block. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void breakingItDropsTheItemsAndKeepsTheMetal(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 1), CastTarget.DEFAULT);
        run(caster);
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), RAW_IRON_STANDARD - INGOT, "half an ingot left over");
        order(helper, caster, new ItemStack(Items.RAW_IRON, 20), CastTarget.DEFAULT);
        steps(caster, 3);
        helper.assertTrue(caster.batch() != null && !caster.input().isEmpty(), "some melting, some waiting");

        helper.getLevel().destroyBlock(helper.absolutePos(CASTER), true);
        helper.assertValueEqual(dropped(helper, Items.RAW_IRON), 20, "raw iron on the ground");
        helper.assertValueEqual(dropped(helper, Items.IRON_INGOT), 1, "ingots on the ground");
        helper.assertValueEqual(dropped(helper, ForgeweaveItems.SEARED_CASTER.get()), 1, "Casters on the ground");

        ItemStack block = helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem)
                .filter(stack -> stack.is(ForgeweaveItems.SEARED_CASTER.get())).findFirst().orElseThrow();
        SearedCasterBlockEntity again = placeCaster(helper, CASTER, Direction.SOUTH);
        again.applyComponentsFromItemStack(block);
        helper.assertValueEqual(again.leftovers().getFluidAmount(), RAW_IRON_STANDARD - INGOT, "metal in the placed block");
        helper.getEntities(EntityTypes.ITEM).forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFullOutputKeepsTheRestOfTheBatch(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 6), CastTarget.DEFAULT);
        for (int slot = 0; slot < 8; slot++) {
            caster.output().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        caster.output().setItem(8, new ItemStack(Items.IRON_INGOT, 62));
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 64, "ingots that still fit");
        helper.assertValueEqual(iron(caster), 62 * INGOT + 6 * RAW_IRON_STANDARD, "mB of iron with a full output");
        assertStatus(helper, caster, "output_full");
        IFluidHandler pipe = CasterSidesGameTests.fluid(helper, Direction.DOWN);
        helper.assertTrue(pipe.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "metal that still has casts to fill is not up for grabs");

        caster = reload(helper, CASTER);
        caster.output().removeItem(8, 64);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 7, "the rest of the 9 once there is room");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), 0, "leftover iron");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aByproductIsCastToo(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.CHAINMAIL_BOOTS), CastTarget.DEFAULT);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 2, "ingots from 384 mB of iron");
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_STEEL.get()), 1, "ingots from 192 mB of steel");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), 384 + 192 - 3 * INGOT, "metal left over");
        helper.succeed();
    }

    /** Half an ingot is left after every odd raw iron, and the next batch picks it up. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void leftoversJoinTheNextBatchOrAPipe(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        for (int ingots : new int[] {1, 3}) {
            order(helper, caster, new ItemStack(Items.RAW_IRON), CastTarget.DEFAULT);
            run(caster);
            helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), ingots, "ingots in total");
        }
        order(helper, caster, new ItemStack(Items.RAW_IRON), CastTarget.DEFAULT);
        run(caster);
        IFluidHandler pipe = CasterSidesGameTests.fluid(helper, Direction.DOWN);
        helper.assertValueEqual(pipe.fill(new FluidStack(iron(), 100), IFluidHandler.FluidAction.EXECUTE), 0,
                "fluid a pipe may push in");
        helper.assertValueEqual(pipe.drain(1000, IFluidHandler.FluidAction.EXECUTE).getAmount(), INGOT / 2, "leftovers piped out");
        helper.succeed();
    }

    // ------------------------------------------------------------------ casting from a tank

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void twoCastersShareOneTank(GameTestHelper helper) {
        SearedReservoirBlockEntity reservoir = reservoir(helper);
        reservoir.tank().fill(new FluidStack(iron(), 20 * INGOT + 50), IFluidHandler.FluidAction.EXECUTE);
        SearedCasterBlockEntity[] both = {helper.getBlockEntity(CASTER, SearedCasterBlockEntity.class),
                helper.getBlockEntity(SECOND, SearedCasterBlockEntity.class)};
        run(both);
        helper.assertValueEqual(ingots(both), 20, "ingots from 20 ingots' worth");
        helper.assertValueEqual(reservoir.tank().getFluidAmount(), 50, "mB left in the tank");
        assertStatus(helper, both[0], "tank_low");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aReservoirCasterOnlyCastsFromTheTank(GameTestHelper helper) {
        reservoir(helper);
        SearedCasterBlockEntity caster = helper.getBlockEntity(CASTER, SearedCasterBlockEntity.class);
        helper.assertTrue(caster.castsFromTank(), "a reservoir has no heat to melt on");
        caster.setCastsFromTank(false);
        helper.assertTrue(caster.castsFromTank(), "and no way to pick one");
        helper.assertFalse(caster.accept(List.of(new ItemStack(Items.RAW_IRON)), CastTarget.DEFAULT, false), "no items either");
        helper.assertFalse(caster.view().hasFuel() || caster.view().canUseInput(), "no fuel gauge, no input button");
        helper.succeed();
    }

    /** The player picks which fluid. Nothing melts, so nothing burns. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void fromTankCastsThePickedFluidWithoutFuel(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        SmelteryTank tank = core(helper).tank();
        Fluid gold = ForgeweaveFluids.GOLD.still().get();
        tank.fill(new FluidStack(iron(), 2 * INGOT), IFluidHandler.FluidAction.EXECUTE);
        tank.fill(new FluidStack(gold, 3 * INGOT), IFluidHandler.FluidAction.EXECUTE);
        caster.setCastsFromTank(true);
        caster.pickTankFluid(tank.fluids().getFirst().is(gold) ? 0 : 1);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.GOLD_INGOT), 3, "gold ingots");
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 0, "iron ingots nobody asked for");
        helper.assertValueEqual(tank.getFluidAmount(), 2 * INGOT, "iron still in the tank");
        helper.assertValueEqual(burnTicks(helper), 0, "burn ticks");
        assertStatus(helper, caster, "tank_empty");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFurnaceCasterMeltsOnTheFurnacesFuel(GameTestHelper helper) {
        SearedFurnaceBlockEntity furnace = furnace(helper);
        SearedTankBlockEntity tank = helper.getBlockEntity(SearedFurnaceGameTests.TANK_POS, SearedTankBlockEntity.class);
        tank.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        SearedCasterBlockEntity caster = helper.getBlockEntity(CASTER, SearedCasterBlockEntity.class);
        caster.setCastsFromTank(true);
        helper.assertFalse(caster.castsFromTank(), "a furnace has no tank to cast from");
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots at a furnace's 1.5x");
        helper.assertTrue(tank.tank().getFluidAmount() < SearedTankBlockEntity.CAPACITY, "and it burned lava");
        helper.assertTrue(furnace.isFormed(), "the furnace still stands");
        helper.succeed();
    }

    // ------------------------------------------------------------------ the energized tank

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void energyAloneMeltsABatchAndPaysForEveryStep(GameTestHelper helper) {
        SearedCasterBlockEntity[] both = energized(helper, EnergizedTankGameTests.FULL);
        EnergizedTankBlockEntity tank = EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A);
        order(helper, both[0], new ItemStack(Items.RAW_IRON, 1), CastTarget.DEFAULT);
        int steps = runBatch(both[0]);
        int alone = EnergizedTankGameTests.FULL - tank.buffer().getEnergyStored();
        helper.assertValueEqual(count(both[0].output(), Items.IRON_INGOT), 1, "ingots without a drop of lava");
        helper.assertValueEqual(alone, steps * LAVA_COST, "FE for " + steps + " steps");
        helper.assertTrue(both[0].view().energyCapacity() > 0 && both[0].view().temperature() > 0,
                "the fuel gauge shows the energized tank");

        tank.buffer().receiveEnergy(EnergizedTankGameTests.FULL, false);
        both[0].output().clearContent();
        both[0].leftovers().drain(1000, IFluidHandler.FluidAction.EXECUTE);
        for (SearedCasterBlockEntity caster : both) {
            order(helper, caster, new ItemStack(Items.RAW_IRON, 1), CastTarget.DEFAULT);
        }
        run(both);
        helper.assertValueEqual(EnergizedTankGameTests.FULL - tank.buffer().getEnergyStored(), 2 * alone, "FE for two Casters");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void overdriveMeltsFasterAndCostsMore(GameTestHelper helper) {
        int[] steps = new int[2];
        int[] spent = new int[2];
        for (int run = 0; run < 2; run++) {
            clear(helper);
            SearedCasterBlockEntity caster = energized(helper, EnergizedTankGameTests.FULL)[0];
            EnergizedTankBlockEntity tank = EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A);
            if (run == 1) {
                tank.toggleOverdrive();
            }
            order(helper, caster, new ItemStack(Items.RAW_IRON, 1), CastTarget.DEFAULT);
            steps[run] = runBatch(caster);
            spent[run] = EnergizedTankGameTests.FULL - tank.buffer().getEnergyStored();
        }
        helper.assertValueEqual(steps[1], (steps[0] + 1) / 2, "steps on overdrive against " + steps[0]);
        helper.assertValueEqual(spent[1], steps[1] * 2 * LAVA_COST, "FE on overdrive");
        helper.succeed();
    }

    /** Runs dry with lava in the wall: the lava takes over, as it does for the core. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anEmptyBufferFallsBackToTheWallTank(GameTestHelper helper) {
        SearedCasterBlockEntity caster = energized(helper, 5 * LAVA_COST)[0];
        wallTank(helper).fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE);
        order(helper, caster, new ItemStack(Items.RAW_IRON, 1), CastTarget.DEFAULT);
        steps(caster, 5);
        helper.assertValueEqual(wallTank(helper).getFluidAmount(), 1000, "lava while the energy lasts");
        int steps = 5 + runBatch(caster);
        helper.assertValueEqual(burnTicks(helper, 1000), steps - 5, "burn ticks once the energy ran out");
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 1, "ingots");
        helper.succeed();
    }

    /** No tick is called by hand here: it has to go to sleep and get up by itself. */
    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void aBatchThatRanOutOfEnergyGoesOnWhenSomeArrives(GameTestHelper helper) {
        SearedCasterBlockEntity caster = energized(helper, 5 * LAVA_COST)[0];
        EnergizedTankBlockEntity tank = EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A);
        order(helper, caster, new ItemStack(Items.RAW_IRON, 1), CastTarget.DEFAULT);
        int[] progress = new int[1];
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    progress[0] = caster.batch().progress();
                    helper.assertTrue(progress[0] > 0, "the energy it had went into the batch");
                    helper.assertValueEqual(tank.buffer().getEnergyStored(), 0, "FE left");
                    assertStatus(helper, caster, "no_fuel_energy");
                    helper.assertFalse(scheduled(helper), "it must sleep instead of asking every tick");
                    tank.buffer().receiveEnergy(3 * LAVA_COST, false);
                    helper.assertTrue(scheduled(helper), "energy has to wake it");
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertValueEqual(caster.batch().progress(), progress[0] / 5 * 8, "progress after 3 more steps");
                    helper.assertValueEqual(caster.batch().count(), 1, "items in the batch");
                    helper.assertValueEqual(tank.buffer().getEnergyStored(), 0, "FE left");
                })
                .thenSucceed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theCoreAndTwoCastersNeverSpendEnergyTheTankLacks(GameTestHelper helper) {
        SearedCasterBlockEntity[] both = energized(helper, 31 * LAVA_COST + 50);
        SmelteryControllerBlockEntity core = core(helper);
        EnergizedTankBlockEntity tank = EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A);
        helper.assertTrue(core.insertForMelting(new ItemStack(Items.IRON_BLOCK)).isEmpty(), "the core takes a block");
        for (SearedCasterBlockEntity caster : both) {
            order(helper, caster, new ItemStack(Items.IRON_BLOCK), CastTarget.DEFAULT);
        }
        int paid = 0;
        for (int step = 0; step < 40; step++) {
            paid += core.meltTick() ? 1 : 0;
            for (SearedCasterBlockEntity caster : both) {
                int before = caster.batch() == null ? 0 : caster.batch().progress();
                caster.workTick();
                paid += caster.batch() != null && caster.batch().progress() > before ? 1 : 0;
            }
        }
        helper.assertValueEqual(paid, 31, "steps taken by the core and both Casters");
        helper.assertValueEqual(tank.buffer().getEnergyStored(), 50, "FE too little for one more step");
        helper.succeed();
    }

    /** The tank's screen counts what the core and both Casters really pay, and goes back once they stop. */
    @GameTest(template = "smeltery", timeoutTicks = 700)
    public static void theTimeLeftCountsEveryoneWhoPays(GameTestHelper helper) {
        SearedCasterBlockEntity[] both = energized(helper, EnergizedTankGameTests.FULL);
        EnergizedTankBlockEntity tank = EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A);
        EnergizedTankMenu menu = EnergizedTankGameTests.openMenu(helper, EnergizedTankGameTests.TANK_A,
                helper.makeMockPlayer(GameType.SURVIVAL));
        for (int slot = 0; slot < 2; slot++) {
            core(helper).insertForMelting(new ItemStack(Items.EMERALD_BLOCK));
        }
        int window = EnergizedHeat.PAYMENT_WINDOW_TICKS;
        helper.startSequence()
                .thenIdle(window + 20)
                .thenExecute(() -> {
                    helper.assertTrue(menu.heating(), "the core must still be melting, or this proves nothing");
                    helper.assertValueEqual(menu.secondsLeft(helper.getLevel()), alone(tank), "seconds with only the core at work");
                    for (SearedCasterBlockEntity caster : both) {
                        order(helper, caster, new ItemStack(Items.RAW_IRON, 64), CastTarget.DEFAULT);
                    }
                    tank.buffer().receiveEnergy(EnergizedTankGameTests.FULL, false);
                })
                .thenIdle(window + 20)
                .thenExecute(() -> {
                    long left = menu.secondsLeft(helper.getLevel());
                    helper.assertTrue(Math.abs(left - alone(tank) / 3) <= 3,
                            "three payers must cut " + alone(tank) + " s to about a third, got " + left);
                    core(helper).meltingContainer().clearContent();
                    for (SearedCasterBlockEntity caster : both) {
                        helper.getLevel().setBlockAndUpdate(caster.getBlockPos(), ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState());
                    }
                })
                .thenIdle(window + 20)
                .thenExecute(() -> helper.assertValueEqual(menu.secondsLeft(helper.getLevel()), alone(tank), "seconds once nothing works"))
                .thenSucceed();
    }

    /** What the tank's screen says while only the core melts. */
    private static long alone(EnergizedTankBlockEntity tank) {
        return EnergizedHeat.secondsLeft(tank.buffer().getEnergyStored(), tank.costPerMeltTick(), 0);
    }

    // ------------------------------------------------------------------ switches

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theToggleOffIdlesItAndGivesEverythingBack(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        run(caster);
        order(helper, caster, new ItemStack(Items.RAW_IRON, 20), CastTarget.DEFAULT);
        steps(caster, 5);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        try {
            ForgeweaveConfig.SEARED_CASTER.set(false);
            int burned = burnTicks(helper);
            steps(caster, 20);
            assertStatus(helper, caster, "disabled");
            helper.assertValueEqual(burnTicks(helper), burned, "burn ticks while switched off");
            helper.assertFalse(caster.canTake(new ItemStack(Items.RAW_IRON), CastTarget.DEFAULT), "nothing goes in");
            SearedCasterMenu menu = (SearedCasterMenu) caster.createMenu(1, player.getInventory(), player);
            for (int slot = 0; slot < SearedCasterMenu.INPUT_START + 18; slot++) {
                menu.quickMoveStack(player, slot);
            }
            helper.assertValueEqual(player.getInventory().countItem(Items.RAW_IRON), 20, "raw iron, the running batch included");
            helper.assertValueEqual(player.getInventory().countItem(Items.IRON_INGOT), 3, "ingots");
        } finally {
            ForgeweaveConfig.SEARED_CASTER.set(true);
        }
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots once it is on again");
        helper.succeed();
    }

    /** The recipes are cached here, and a material group can be switched off and on again without a reload. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aSwitchedOffMaterialGoesBackToTheInput(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        ItemStack amethystBronze = new ItemStack(ForgeweaveItems.INGOT_AMETHYST_BRONZE.get(), 9);
        caster.selectCast(nuggetCast());
        order(helper, caster, amethystBronze.copy(), CastTarget.DEFAULT);
        steps(caster, 5);
        helper.assertValueEqual(caster.batch().count(), 1, "ingots melting: nine nuggets each, nine slots");
        try {
            ForgeweaveConfig.MODERN_MATERIALS.set(false);
            helper.assertFalse(caster.canTake(amethystBronze, CastTarget.DEFAULT), "no more goes in");
            steps(caster, 200);
            helper.assertTrue(caster.batch() == null && caster.output().isEmpty(), "nothing is made of it");
            helper.assertValueEqual(count(caster.input(), amethystBronze.getItem()), 9, "ingots back in the input");
            assertStatus(helper, caster, "cannot_cast");
        } finally {
            ForgeweaveConfig.MODERN_MATERIALS.set(true);
        }
        run(caster);
        helper.assertTrue(caster.input().isEmpty() && !caster.output().isEmpty(), "it goes on once the group is back");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void redstonePausesItWithTheBatchIntact(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        steps(caster, 5);
        int progress = caster.batch().progress();
        helper.setBlock(BEFORE_CASTER, Blocks.REDSTONE_BLOCK);
        helper.assertValueEqual(caster.workTick(), 0, "ticks until the next step while powered");
        assertStatus(helper, caster, "redstone");
        helper.assertValueEqual(caster.batch().progress(), progress, "progress while powered");
        helper.assertFalse(helper.getBlockState(CASTER).getValue(SearedCasterBlock.WORKING), "the front goes dark");
        helper.setBlock(BEFORE_CASTER, Blocks.AIR);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots after the signal");
        helper.succeed();
    }

    /** From a hopper's insert to a chest in front, on nothing but the block's own scheduled ticks. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void itFillsTheChestInFrontByItself(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        helper.setBlock(BEFORE_CASTER, Blocks.CHEST);
        helper.assertValueEqual(items(helper, CASTER, Direction.UP).insertItem(0, new ItemStack(Items.RAW_IRON, 2), false)
                .getCount(), 0, "raw iron a hopper couldn't place");
        helper.succeedWhen(() -> {
            helper.assertValueEqual(count(helper.getBlockEntity(BEFORE_CASTER, ChestBlockEntity.class), Items.IRON_INGOT), 3, "ingots in the chest");
            helper.assertTrue(caster.output().isEmpty(), "nothing stays behind");
            helper.assertFalse(scheduled(helper), "and it goes back to sleep");
        });
    }

    // ------------------------------------------------------------------ the screen's side

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theMenuSortsItemsAndGuardsOrders(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SearedCasterMenu menu = (SearedCasterMenu) caster.createMenu(1, player.getInventory(), player);
        int firstPlayerSlot = SearedCasterMenu.INPUT_START + 18;
        player.getInventory().setItem(9, ForgeweaveItems.CAST_NUGGET.toStack());
        player.getInventory().setItem(10, new ItemStack(Items.RAW_IRON, 40));
        player.getInventory().setItem(11, new ItemStack(Items.STICK, 5));
        for (int slot = 0; slot < 3; slot++) {
            menu.quickMoveStack(player, firstPlayerSlot + slot);
        }
        helper.assertValueEqual(player.getInventory().countItem(ForgeweaveItems.CAST_NUGGET.get()), 1, "a cast goes nowhere either");
        helper.assertValueEqual(count(caster.input(), Items.RAW_IRON), 40, "raw iron goes to the input");
        helper.assertValueEqual(player.getInventory().countItem(Items.STICK), 5, "a stick goes nowhere");

        order(helper, caster, new ItemStack(Items.RAW_IRON, 3), nuggetCast());
        int ordered = caster.input().queue().getLast();
        helper.assertFalse(menu.getSlot(SearedCasterMenu.INPUT_START + ordered).mayPlace(new ItemStack(Items.RAW_IRON)),
                "nobody can slip raw iron into an order");
        helper.assertTrue(menu.getSlot(SearedCasterMenu.INPUT_START + ordered).mayPickup(player), "but it can be called off");
        helper.succeed();
    }

    /** The cast in the packet is whatever a client says it is. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    @SuppressWarnings("removal")
    public static void onlyAPlayerInReachSelectsACastThereIs(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(Vec3.atCenterOf(BEFORE_CASTER)));
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        player.openMenu(caster);
        int id = player.containerMenu.containerId;
        CastTarget clay = CastTarget.of(ForgeweaveItems.CLAY_CASTS.values().iterator().next().get());
        for (CastTarget made : List.of(CastTarget.DEFAULT, clay, CastTarget.of(Items.STICK), CastTarget.parse("goneaway:cast_widget"),
                nuggetCast().withAlloy(AlloyCasterGameTests.MANYULLYN))) {
            helper.assertFalse(new SelectCastPayload(id, made).handle(player), "a cast there isn't: " + made.key());
        }
        helper.assertFalse(new SelectCastPayload(id + 1, nuggetCast()).handle(player), "another screen");
        player.snapTo(helper.absoluteVec(Vec3.atCenterOf(BEFORE_CASTER)).add(0, 0, 30));
        helper.assertFalse(new SelectCastPayload(id, nuggetCast()).handle(player), "too far away");
        player.snapTo(helper.absoluteVec(Vec3.atCenterOf(BEFORE_CASTER)));
        helper.assertValueEqual(caster.selectedCast(), AlloyCasterGameTests.ingotCast(), "the selection after all that");
        helper.assertTrue(new SelectCastPayload(id, nuggetCast()).handle(player), "a cast there is, from close by");
        helper.assertValueEqual(caster.selectedCast(), nuggetCast(), "the selection");
        player.closeContainer();
        helper.assertFalse(new SelectCastPayload(id, AlloyCasterGameTests.ingotCast()).handle(player), "a closed screen");
        helper.succeed();
    }

    /** What a client gets to show, over the wire like on a dedicated server. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theCastsReachTheClientInOrder(GameTestHelper helper) {
        SearedCasterBlockEntity caster = smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        caster.selectCast(CastTarget.BASIN);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        CasterCastsPayload.STREAM_CODEC.encode(buf, new CasterCastsPayload(7, caster.casts()));
        helper.assertValueEqual(CasterCastsPayload.STREAM_CODEC.decode(buf), new CasterCastsPayload(7, caster.casts()), "the list");
        SelectCastPayload.STREAM_CODEC.encode(buf, new SelectCastPayload(7, nuggetCast()));
        helper.assertValueEqual(SelectCastPayload.STREAM_CODEC.decode(buf), new SelectCastPayload(7, nuggetCast()), "a pick");
        CasterView.STREAM_CODEC.encode(buf, caster.view());
        helper.assertValueEqual(CasterView.STREAM_CODEC.decode(buf).selected(), CastTarget.BASIN, "the selection");
        buf.release();
        helper.succeed();
    }

    // ------------------------------------------------------------------ rigs

    private static CastTarget nuggetCast() {
        return CastTarget.of(ForgeweaveItems.CAST_NUGGET.get());
    }

    /** A formed 3x3x1 smeltery full of lava, with a Caster as it is placed: on the ingot cast. */
    static SearedCasterBlockEntity smeltery(GameTestHelper helper, Block core) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 1);
        SearedCasterBlockEntity caster = placeCaster(helper, CASTER, Direction.SOUTH);
        lightUp(helper, core);
        return caster;
    }

    private static SearedCasterBlockEntity[] twoCasters(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 1);
        SearedCasterBlockEntity[] both = {placeCaster(helper, CASTER, Direction.SOUTH),
                placeCaster(helper, SECOND, Direction.SOUTH)};
        lightUp(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        return both;
    }

    /** 5x6x3 inside, so ninety slots. */
    private static SearedCasterBlockEntity bigSmeltery(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 5, 6, 3);
        SearedCasterBlockEntity caster = placeCaster(helper, new BlockPos(2, 2, 7), Direction.SOUTH);
        lightUp(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        return caster;
    }

    static void lightUp(GameTestHelper helper, Block core) {
        wallTank(helper).fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        SmelteryGameTests.placeCore(helper, core);
        helper.assertTrue(core(helper).isFormed(), "expected a smeltery: " + core(helper).lastResult().getString());
    }

    /** The energized rig: 1x1x2 inside, so two slots, with a Caster in each layer of one wall and no lava. */
    private static SearedCasterBlockEntity[] energized(GameTestHelper helper, int energy) {
        SmelteryControllerBlockEntity core = EnergizedTankGameTests.energizedSmeltery(helper, Fluids.LAVA, energy);
        SearedCasterBlockEntity[] both = {placeCaster(helper, new BlockPos(1, 2, 2), Direction.SOUTH),
                placeCaster(helper, new BlockPos(1, 3, 2), Direction.SOUTH)};
        core.updateStructure();
        helper.assertTrue(core.isFormed(), "expected a smeltery: " + core.lastResult().getString());
        return both;
    }

    private static SearedFurnaceBlockEntity furnace(GameTestHelper helper) {
        SearedFurnaceGameTests.buildFurnace(helper, 3, 3, 1);
        placeCaster(helper, CASTER, Direction.SOUTH);
        return SearedFurnaceGameTests.placeController(helper);
    }

    private static SearedReservoirBlockEntity reservoir(GameTestHelper helper) {
        SearedReservoirGameTests.buildReservoir(helper, 3, 3, 1);
        placeCaster(helper, CASTER, Direction.SOUTH);
        placeCaster(helper, SECOND, Direction.SOUTH);
        return SearedReservoirGameTests.placeController(helper);
    }

    static SearedCasterBlockEntity placeCaster(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, ForgeweaveBlocks.SEARED_CASTER.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, facing));
        SearedCasterBlockEntity caster = helper.getBlockEntity(pos, SearedCasterBlockEntity.class);
        return caster;
    }

    /** Empties the area for a second rig in the same test. */
    static void clear(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 6, 5, 8)) {
            helper.getLevel().removeBlockEntity(helper.absolutePos(pos)); // or it would spill its items
            helper.setBlock(pos, Blocks.AIR);
        }
    }

    /** Saves the block entity, throws it away and loads what was saved, the way a chunk does. */
    @SuppressWarnings("unchecked")
    static <T extends CasterPartBlockEntity> T reload(GameTestHelper helper, BlockPos pos) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        BlockPos at = helper.absolutePos(pos);
        CompoundTag saved = helper.getLevel().getBlockEntity(at).saveWithFullMetadata(registries);
        helper.getLevel().removeBlockEntity(at);
        helper.getLevel().setBlockEntity(BlockEntity.loadStatic(at, helper.getBlockState(pos), saved, registries));
        return (T) helper.getLevel().getBlockEntity(at);
    }

    // ------------------------------------------------------------------ driving it

    static void order(GameTestHelper helper, SearedCasterBlockEntity caster, ItemStack stack, CastTarget target) {
        helper.assertTrue(caster.accept(List.of(stack), target, false),
                "expected the Caster to take " + stack.getCount() + " " + stack.getItem());
    }

    static void steps(CasterBlockEntity caster, int steps) {
        for (int step = 0; step < steps; step++) {
            caster.workTick();
        }
    }

    /** Works until the Casters stop asking for the next step. */
    static void run(CasterBlockEntity... casters) {
        boolean busy = true;
        for (int step = 0; step < MANY_STEPS && busy; step++) {
            busy = false;
            for (CasterBlockEntity caster : casters) {
                busy |= caster.workTick() == CasterBlockEntity.WORK_INTERVAL_TICKS;
            }
        }
    }

    /** Works until the running batch is done, starting one if need be. Returns the steps that took. */
    private static int runBatch(SearedCasterBlockEntity caster) {
        int steps = 0;
        do {
            caster.workTick();
            steps++;
        } while (caster.batch() != null && steps < MANY_STEPS);
        return steps;
    }

    // ------------------------------------------------------------------ reading it

    static SmelteryControllerBlockEntity core(GameTestHelper helper) {
        return helper.getBlockEntity(SmelteryGameTests.CORE_POS, SmelteryControllerBlockEntity.class);
    }

    private static FluidTank wallTank(GameTestHelper helper) {
        return helper.getBlockEntity(SmelteryGameTests.TANK_POS, SearedTankBlockEntity.class).tank();
    }

    static int burnTicks(GameTestHelper helper) {
        return burnTicks(helper, SearedTankBlockEntity.CAPACITY);
    }

    /** Burn ticks used since the wall tank held {@code full}: lava gives 100 for every 50 mB. */
    private static int burnTicks(GameTestHelper helper, int full) {
        return (full - wallTank(helper).getFluidAmount()) * 2 - core(helper).fuelBurnTicksRemaining();
    }

    private static Fluid iron() {
        return ForgeweaveFluids.IRON.still().get();
    }

    static int count(Container container, Item item) {
        return container.countItem(item);
    }

    static int ingots(SearedCasterBlockEntity... casters) {
        int total = 0;
        for (SearedCasterBlockEntity caster : casters) {
            total += count(caster.output(), Items.IRON_INGOT);
        }
        return total;
    }

    static int rawIronInside(SearedCasterBlockEntity... casters) {
        int total = 0;
        for (SearedCasterBlockEntity caster : casters) {
            total += count(caster.input(), Items.RAW_IRON);
            total += caster.batch() == null || caster.batch().isMolten() ? 0 : caster.batch().count();
        }
        return total;
    }

    /** All the iron in a Standard Core's Caster, in mB, whatever shape it is in. */
    static int iron(SearedCasterBlockEntity caster) {
        return rawIronInside(caster) * RAW_IRON_STANDARD + ingots(caster) * INGOT + caster.leftovers().getFluidAmount();
    }

    static int dropped(GameTestHelper helper, Item item) {
        return helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem).filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount).sum();
    }

    static IItemHandler items(GameTestHelper helper, BlockPos pos, Direction side) {
        return TransferBridge.itemsAt(helper.getLevel(), helper.absolutePos(pos), side);
    }

    private static int comparator(GameTestHelper helper) {
        return helper.getBlockState(CASTER).getAnalogOutputSignal(helper.getLevel(), helper.absolutePos(CASTER), Direction.NORTH);
    }

    /** The one Caster of a rig, whichever wall it is in. */
    private static boolean scheduled(GameTestHelper helper) {
        for (BlockPos pos : List.of(CASTER, new BlockPos(1, 2, 2))) {
            if (helper.getBlockState(pos).is(ForgeweaveBlocks.SEARED_CASTER.get())) {
                return helper.getLevel().getBlockTicks().hasScheduledTick(helper.absolutePos(pos),
                        ForgeweaveBlocks.SEARED_CASTER.get());
            }
        }
        return false;
    }

    static void assertStatus(GameTestHelper helper, CasterBlockEntity caster, String key) {
        String actual = caster.status().text().getContents() instanceof TranslatableContents contents
                ? contents.getKey() : "<none>";
        helper.assertValueEqual(actual, "gui.forgeweave.seared_caster.status." + key, "status");
    }
}
