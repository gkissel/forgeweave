package dev.gkissel.forgeweave.gametest;

import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.burnTicks;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.items;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

import javax.annotation.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueOutput;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterStep;
import dev.gkissel.forgeweave.caster.CasterSteps;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.compat.scc.SccPort;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Super Cool Calculator's orders through a Caster (issue #1328), without the mod: these make the calls it
 * makes, in its order and all in one tick. A real network has run the same orders by hand, see the PR.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SccPortGameTests {

    // ------------------------------------------------------------------ steps

    /** What SCC plans with. The client and the server each build their own list and only ids go between them. */
    @GameTest(template = "empty")
    public static void theStepsAreStableAndLeaveMadeThingsAlone(GameTestHelper helper) {
        CasterSteps steps = CasterSteps.of(helper.getLevel().registryAccess());
        CasterSteps.forget();
        CasterSteps again = CasterSteps.of(helper.getLevel().registryAccess());
        helper.assertTrue(steps != again, "forget() has the list built again");
        helper.assertValueEqual(again.stamp(), steps.stamp(), "the stamp of the same recipes");

        for (CasterStep step : steps.all()) {
            helper.assertTrue(again.get(step.id()) != null, step.id() + " must have the same id every time");
            helper.assertFalse(step.id().toString().contains("|"), "SCC can't save a plan with this id: " + step.id());
            for (CasterStep.Input input : step.inputs()) {
                helper.assertTrue(input.count() > 0 && !input.items().isEmpty(), step.id() + " needs something");
                for (ItemStack item : input.items()) {
                    helper.assertFalse(item.isDamageableItem(), step.id() + " melts gear: " + item);
                    helper.assertFalse(item.is(Items.ANVIL) || item.is(Items.IRON_DOOR) || item.is(Items.RAIL),
                            step.id() + " melts something made of its metal: " + item);
                }
            }
        }
        helper.assertTrue(StreamSupport.stream(steps.all().spliterator(), false).anyMatch(step -> !step.isAlloy()
                        && step.inputs().getFirst().takes(new ItemStack(Items.SAND))),
                "a melt with no refined form keeps its items");
        helper.succeed();
    }

    // ------------------------------------------------------------------ one order

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aStepIsCastInItsOwnCastUnderEveryCore(GameTestHelper helper) {
        Block[] cores = {ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(),
                ForgeweaveBlocks.END_CORE.get(), ForgeweaveBlocks.DEEP_CORE.get()};
        for (SmelteryCore core : SmelteryCore.values()) {
            SearedCasterGameTests.clear(helper);
            SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, cores[core.ordinal()]);
            caster.rack().setItem(1, ForgeweaveItems.CAST_NUGGET.toStack());
            caster.rack().setDefault(1);
            Network network = new Network(caster);
            for (SmelteryCore other : SmelteryCore.values()) {
                helper.assertValueEqual(network.port.runsStep(iron(helper, other).id().toString()), other == core,
                        core + " runs a step counted for " + other);
            }
            CasterStep step = iron(helper, core);
            helper.assertTrue(network.push(step), "the push goes through under " + core);
            helper.assertValueEqual(caster.input().target(0), CastTarget.of(ForgeweaveItems.CAST_INGOT.get()),
                    "the order names the ingot cast, not the default");
            run(caster);
            helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), step.outputs().getFirst().getCount(),
                    "ingots under " + core + ", as many as the step says");
            helper.assertValueEqual(caster.leftovers().getFluidAmount(), 0, "nothing left over under " + core);
            helper.assertTrue(caster.rack().getItem(0).is(ForgeweaveItems.CAST_INGOT.get()), "the cast stays on the rack");
        }
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aBlockGoesThroughTheBasinWithoutACast(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        CasterStep step = find(helper, Items.GOLD_BLOCK, Items.RAW_GOLD, SmelteryCore.NETHER);
        helper.assertTrue(step.usesBasin(), "a block is the basin's work");
        helper.assertTrue(new Network(caster).push(step), "the basin is always there");
        helper.assertTrue(caster.input().target(0).isBasin(), "the order names the basin");
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.GOLD_BLOCK), step.outputs().getFirst().getCount(), "blocks");
        helper.succeed();
    }

    /** Both metals have to be in before anything is, or the first one would wait in the Caster for good. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAlloyGoesInWholeAndNamesItself(GameTestHelper helper) {
        CasterStep step = StreamSupport.stream(CasterSteps.of(helper.getLevel().registryAccess()).all().spliterator(), false)
                .filter(found -> found.outputs().getFirst().is(ForgeweaveItems.INGOT_ROSE_GOLD.get()) && found.isAlloy() && found.core() == null)
                .findFirst().orElseThrow();
        helper.assertFalse(new Network(SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get())).port
                .runsStep(step.id().toString()), "a Seared Caster can't mix");

        SearedCasterGameTests.clear(helper);
        AlloyCasterBlockEntity alloy = AlloyCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        Network network = new Network(alloy);
        helper.assertTrue(network.port.runsStep(step.id().toString()), "the ingot cast is on its rack");
        IItemHandler face = network.face(SideMode.IN_AND_OUT);
        CasterStep.Input first = step.inputs().getFirst();
        helper.assertTrue(face.insertItem(0, first.items().getFirst().copyWithCount(first.count()), false).isEmpty(), "the first metal");
        helper.assertTrue(alloy.input().isEmpty(), "nothing is in the Caster before the step is complete");
        network.port.settle();
        helper.assertValueEqual(network.handedBack.size(), 1, "half a step comes back");
        network.handedBack.clear();

        helper.assertTrue(network.push(step), "the whole step");
        run(alloy);
        helper.assertValueEqual(count(alloy.output(), ForgeweaveItems.INGOT_ROSE_GOLD.get()), step.outputs().getFirst().getCount(),
                "rose gold, though manyullyn is the picked alloy");
        helper.succeed();
    }

    // ------------------------------------------------------------------ what stops one

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aMissingCastIsAMissingTool(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        Network network = new Network(caster);
        CasterStep step = iron(helper, SmelteryCore.NETHER);
        List<ItemStack> held = network.port.heldTools();
        helper.assertValueEqual(held.stream().filter(tool -> tool.is(ForgeweaveItems.CAST_INGOT.get())).count(), 2L,
                "the cast by itself and under this core");
        helper.assertTrue(held.stream().noneMatch(tool -> ItemStack.isSameItemSameComponents(tool, ForgeweaveItems.CAST_INGOT.toStack())),
                "a cast in the network's storage must not pass for one on a rack");

        caster.rack().setItem(0, ItemStack.EMPTY);
        helper.assertTrue(network.port.heldTools().stream().noneMatch(tool -> tool.is(ForgeweaveItems.CAST_INGOT.get())),
                "off the rack, off the list");
        helper.assertFalse(network.push(step), "no cast, no push");
        helper.assertTrue(caster.input().isEmpty() && network.handedBack.isEmpty(), "nothing moved");
        helper.succeed();
    }

    /** Items in a cold smeltery would sit there for good. Asking every tick must not light the fuel either. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aColdSmelteryTakesNothing(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        CasterStep step = iron(helper, SmelteryCore.NETHER);
        Network network = new Network(caster);
        helper.assertTrue(network.port.runsStep(step.id().toString()), "lava melts iron");
        helper.assertValueEqual(burnTicks(helper), 0, "asking lights nothing");

        IFluidHandler tank = TransferBridge.fluidAt(helper.getLevel(), helper.absolutePos(SmelteryGameTests.TANK_POS), null);
        tank.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
        helper.runAfterDelay(CasterBlockEntity.WORK_INTERVAL_TICKS + 1, () -> {
            helper.assertFalse(network.port.runsStep(step.id().toString()), "no fuel, no step");
            helper.assertFalse(network.push(step), "no fuel, no push");
            helper.assertTrue(caster.input().isEmpty(), "nothing went in");
            helper.succeed();
        });
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFullInputRefusesTheWholeStep(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        for (int slot = 0; slot < caster.input().getContainerSize(); slot++) {
            caster.input().setItem(slot, new ItemStack(Items.RAW_COPPER, 64));
        }
        Network network = new Network(caster);
        helper.assertFalse(network.push(iron(helper, SmelteryCore.NETHER)), "no slot for the iron");
        helper.assertValueEqual(count(caster.input(), Items.RAW_IRON), 0, "none of it went in");
        helper.succeed();
    }

    // ------------------------------------------------------------------ what SCC sees

    /** SCC takes a machine without the step's items in it for idle, and would run the step a second time. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aBatchAtWorkIsInSightAndOutOfReach(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        CasterStep step = iron(helper, SmelteryCore.NETHER);
        Network network = new Network(caster);
        network.push(step);
        caster.workTick();
        helper.assertTrue(caster.batch() != null && caster.input().isEmpty(), "the iron is melting");

        IItemHandler face = network.face(SideMode.IN_AND_OUT);
        helper.assertTrue(IntStream.range(0, face.getSlots()).anyMatch(index -> step.inputs().getFirst().takes(face.getStackInSlot(index))),
                "the melting iron shows in a slot");
        for (int index = 0; index < face.getSlots(); index++) {
            helper.assertTrue(face.extractItem(index, 64, false).isEmpty(), "slot " + index + " gives nothing");
        }
        helper.assertTrue(IntStream.range(0, face.getSlots()).anyMatch(index -> face.getStackInSlot(index).is(ForgeweaveItems.CAST_INGOT.get())),
                "SCC looks for the tool of the step on offer here");
        IItemHandler pipe = items(helper, CASTER, Direction.UP);
        helper.assertTrue(IntStream.range(0, pipe.getSlots()).allMatch(index -> pipe.getStackInSlot(index).isEmpty()),
                "a hopper sees none of that");
        helper.succeed();
    }

    /** An ore makes 2 casts of nuggets here. SCC looks in between them too, and for the form of the ore that it sent. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aStepOfSeveralCastsShowsUntilTheLastOne(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        caster.rack().setItem(1, ForgeweaveItems.CAST_NUGGET.toStack());
        CasterStep step = find(helper, Items.IRON_NUGGET, Items.RAW_IRON, SmelteryCore.NETHER);
        int wanted = step.outputs().getFirst().getCount();
        Network network = new Network(caster);
        for (ItemStack form : step.inputs().getFirst().items()) {
            caster.output().clearContent();
            helper.assertTrue(network.push(step, step.orderFor(form.copyWithCount(step.inputs().getFirst().count())), SideMode.IN_AND_OUT), "a run of " + form);
            for (int look = 0; look < 1000 && count(caster.output(), Items.IRON_NUGGET) < wanted; look++) {
                helper.assertTrue(network.shows(form), form + " shows with " + count(caster.output(), Items.IRON_NUGGET) + " of " + wanted + " nuggets cast");
                caster.workTick();
            }
            helper.assertValueEqual(count(caster.output(), Items.IRON_NUGGET), wanted, "nuggets from " + form);
            helper.assertFalse(network.shows(form), form + " is gone once they are all cast");
        }
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theSideSettingsHoldForSccToo(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        CasterStep step = iron(helper, SmelteryCore.NETHER);
        Network network = new Network(caster);
        helper.assertFalse(network.push(step, SideMode.OUTPUT), "an Output face takes nothing");
        helper.assertTrue(network.push(step, SideMode.INPUT), "an Input face does");
        run(caster);
        helper.assertTrue(network.takeAll(SideMode.INPUT).isEmpty(), "but gives nothing");
        helper.assertValueEqual(network.takeAll(SideMode.OUTPUT).stream().mapToInt(ItemStack::getCount).sum(),
                step.outputs().getFirst().getCount(), "the ingots come out at an Output face");
        helper.assertTrue(network.port.modeAt(Direction.UP) == null && network.port.modeAt(null) == null,
                "without an SCC block next to it every face is a plain one");
        helper.succeed();
    }

    /** A world saved while the last metal cools must not look idle to SCC when it comes back. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theWorkIsSavedAndNothingHeldBackIsLost(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        CasterStep step = iron(helper, SmelteryCore.NETHER);
        Network network = new Network(caster);
        network.push(step);
        helper.assertTrue(network.port.runsStep(step.id().toString()), "a second run is on offer");
        network.face(SideMode.INPUT).insertItem(0, order(step).getFirst(), false);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        network.port.save(output);
        helper.assertValueEqual(output.buildResult().getCompoundOrEmpty("scc_given").getListOrEmpty("0").getStringOr(0, ""),
                BuiltInRegistries.ITEM.getKey(order(step).getFirst().getItem()).toString(), "the saved work");
        helper.assertValueEqual(network.handedBack.size(), 1, "a save in the middle of a push gives the items back");
        helper.succeed();
    }

    /** What a transaction puts in counts from its commit on, and an aborted one leaves nothing behind. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAbortedTransactionLeavesNothingBehind(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        CasterStep step = iron(helper, SmelteryCore.NETHER);
        ItemStack input = order(step).getFirst();
        Network network = new Network(caster);
        helper.assertTrue(network.port.runsStep(step.id().toString()), "a step on offer");
        ResourceHandler<ItemResource> view = network.view(SideMode.IN_AND_OUT);
        view.size();
        try (Transaction transaction = Transaction.openRoot()) {
            helper.assertValueEqual(view.insert(0, ItemResource.of(input), input.getCount(), transaction), input.getCount(), "items taken");
            helper.assertValueEqual(network.port.staged().size(), 1, "stacks held back inside the transaction");
        }
        helper.assertTrue(network.port.staged().isEmpty(), "nothing is held back after an abort");

        try (Transaction transaction = Transaction.openRoot()) {
            view.insert(0, ItemResource.of(input), input.getCount(), transaction);
            try (Transaction nested = Transaction.open(transaction)) {
                view.insert(0, ItemResource.of(input), input.getCount(), nested);
            }
            transaction.commit();
        }
        network.port.stepPushed(step.id().toString());
        helper.assertValueEqual(waiting(caster), input.getCount(), "items of the one committed run");
        helper.assertTrue(network.handedBack.isEmpty(), "nothing comes back");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theToggleOffLeavesAPlainCaster(GameTestHelper helper) {
        SearedCasterBlockEntity caster = SearedCasterGameTests.smeltery(helper, ForgeweaveBlocks.NETHER_CORE.get());
        CasterStep step = iron(helper, SmelteryCore.NETHER);
        Network network = new Network(caster);
        helper.assertTrue(network.port.runsStep(step.id().toString()) && !network.port.heldTools().isEmpty(),
                "on by default, or this test proves nothing");
        ForgeweaveConfig.SCC_ORDERS.set(false);
        try {
            helper.assertFalse(network.port.runsStep(step.id().toString()), "no step while it is off");
            helper.assertTrue(network.port.heldTools().isEmpty(), "no tools while it is off");
        } finally {
            ForgeweaveConfig.SCC_ORDERS.set(true);
        }
        helper.assertTrue(network.port.runsStep(step.id().toString()), "and back on without a reload");
        helper.succeed();
    }

    // ------------------------------------------------------------------ behind a Hub

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aHubHoldsTheCastsOfEveryCasterAndSharesTheSteps(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = CasterHubGameTests.twoSeared(helper);
        casters[1].rack().setItem(1, ForgeweaveItems.CAST_NUGGET.toStack());
        Network network = new Network(CasterHubGameTests.hub(helper));
        List<ItemStack> held = network.port.heldTools();
        helper.assertValueEqual(held.stream().filter(tool -> tool.is(ForgeweaveItems.CAST_NUGGET.get())).count(), 2L,
                "the nugget cast by itself and under this core, from the second rack");
        helper.assertValueEqual(held.stream().filter(tool -> tool.is(ForgeweaveItems.CAST_INGOT.get())).count(), 2L,
                "the ingot cast that is on both racks, listed once");

        CasterStep ingots = iron(helper, SmelteryCore.STANDARD);
        for (int time = 0; time < 4; time++) {
            helper.assertTrue(network.push(ingots), "a run of the ingots");
        }
        int perRun = ingots.inputs().getFirst().count();
        helper.assertValueEqual(waiting(casters[0]), 2 * perRun, "items in the first Caster");
        helper.assertValueEqual(waiting(casters[1]), 2 * perRun, "items in the second Caster");

        CasterStep nuggets = find(helper, Items.IRON_NUGGET, Items.IRON_INGOT, null);
        helper.assertTrue(network.push(nuggets), "a run of the nuggets");
        helper.assertValueEqual(waiting(casters[1]), 2 * perRun + nuggets.inputs().getFirst().count(),
                "their items too, in the Caster with that cast");
        run(casters);
        List<ItemStack> made = network.takeAll(SideMode.IN_AND_OUT);
        helper.assertValueEqual(made.stream().filter(stack -> stack.is(Items.IRON_INGOT)).mapToInt(ItemStack::getCount).sum(),
                4 * ingots.outputs().getFirst().getCount(), "ingots out of the Hub");
        helper.assertValueEqual(made.stream().filter(stack -> stack.is(Items.IRON_NUGGET)).mapToInt(ItemStack::getCount).sum(),
                nuggets.outputs().getFirst().getCount(), "nuggets out of the Hub");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aHubSendsAnAlloyToTheAlloyCaster(GameTestHelper helper) {
        CasterHubGameTests.Mixed rig = CasterHubGameTests.mixed(helper);
        Network network = new Network(CasterHubGameTests.hub(helper));
        CasterStep step = StreamSupport.stream(CasterSteps.of(helper.getLevel().registryAccess()).all().spliterator(), false)
                .filter(found -> found.outputs().getFirst().is(ForgeweaveItems.INGOT_ROSE_GOLD.get()) && found.isAlloy() && found.core() == null)
                .findFirst().orElseThrow();
        helper.assertTrue(network.push(step), "both metals through the Hub");
        helper.assertTrue(rig.seared().input().isEmpty() && !rig.alloy().input().isEmpty(), "they are in the Alloy Caster");
        run(rig.alloy());
        helper.assertValueEqual(network.takeAll(SideMode.IN_AND_OUT).stream().filter(stack -> stack.is(ForgeweaveItems.INGOT_ROSE_GOLD.get()))
                .mapToInt(ItemStack::getCount).sum(), step.outputs().getFirst().getCount(), "rose gold out of the Hub");
        helper.succeed();
    }

    /** Out of sight means idle to SCC, so what waits, melts and cools in any Caster has to show at the Hub. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aHubShowsWhatItsCastersWorkOnUntilItIsDone(GameTestHelper helper) {
        SearedCasterBlockEntity caster = CasterHubGameTests.twoSeared(helper)[0];
        caster.rack().setItem(1, ForgeweaveItems.CAST_NUGGET.toStack());
        Network network = new Network(CasterHubGameTests.hub(helper));
        for (Item result : List.of(Items.IRON_INGOT, Items.IRON_NUGGET)) {
            CasterStep step = find(helper, result, Items.RAW_IRON, SmelteryCore.STANDARD);
            int wanted = step.outputs().getFirst().getCount();
            helper.assertTrue(network.push(step), "a run");
            for (int look = 0; look < 1000 && count(caster.output(), result) < wanted; look++) {
                helper.assertTrue(network.shows(step), "it shows with " + count(caster.output(), result) + " of " + wanted + " " + result);
                caster.workTick();
            }
            helper.assertValueEqual(count(caster.output(), result), wanted, result + "");
            caster.workTick();
            helper.assertFalse(network.shows(step), "it is gone once they are all cast");
        }
        helper.succeed();
    }

    /** SCC gives an order up when its items vanish, and a hole in the wall must not look like that. */
    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void aHubStillShowsTheWorkWhileTheWallIsBroken(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = CasterHubGameTests.twoSeared(helper);
        Network network = new Network(CasterHubGameTests.hub(helper));
        CasterStep step = iron(helper, SmelteryCore.STANDARD);
        helper.assertTrue(network.push(step) && network.push(step), "a run for each Caster");
        helper.getLevel().destroyBlock(helper.absolutePos(CASTER), false);
        SearedCasterGameTests.core(helper).updateStructure();
        helper.assertTrue(CasterHubGameTests.hub(helper).casters().isEmpty(), "the smeltery has a hole in it");
        helper.assertTrue(network.shows(step), "the run in the second Caster shows");
        helper.assertTrue(network.port.heldTools().isEmpty(), "but no new one starts");

        helper.setBlock(CASTER, ForgeweaveBlocks.SEARED_BRICKS.get());
        SearedCasterGameTests.core(helper).updateStructure();
        helper.assertTrue(network.shows(step), "it shows with the wall mended");
        run(casters[1]);
        helper.assertFalse(network.shows(step), "and is gone once it is cast, the one of the broken Caster too");
        helper.succeed();
    }

    /** SCC waits for a machine with other items in it. A Hub has Casters to spare, so their other work stays out of sight. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aHubKeepsQuietAboutWorkFromElsewhere(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = CasterHubGameTests.twoSeared(helper);
        Network network = new Network(CasterHubGameTests.hub(helper));
        CasterStep step = iron(helper, SmelteryCore.STANDARD);
        items(helper, CASTER, Direction.UP).insertItem(0, new ItemStack(Items.RAW_COPPER, 8), false);
        helper.assertTrue(network.push(step), "a run next to a hopper's copper");
        IItemHandler face = network.face(SideMode.IN_AND_OUT);
        helper.assertTrue(IntStream.range(0, face.getSlots()).noneMatch(slot -> face.getStackInSlot(slot).is(Items.RAW_COPPER)), "copper in sight");
        helper.assertTrue(network.shows(step), "the run itself shows");

        Network second = new Network(CasterHubGameTests.hub(helper));
        helper.assertFalse(second.shows(step), "a network at another Hub doesn't see it");
        run(casters);
        helper.assertFalse(network.shows(step), "and it is gone once it is cast");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aHubGoesOnWithoutABrokenOrStoppedCaster(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = CasterHubGameTests.twoSeared(helper);
        Network network = new Network(CasterHubGameTests.hub(helper));
        CasterStep step = iron(helper, SmelteryCore.STANDARD);
        int perRun = step.inputs().getFirst().count();
        helper.setBlock(SearedCasterGameTests.BEFORE_CASTER, Blocks.REDSTONE_BLOCK);
        helper.assertTrue(network.push(step) && network.push(step), "two runs while redstone holds the first Caster");
        helper.assertValueEqual(waiting(casters[1]), 2 * perRun, "items, all in the second one");
        helper.setBlock(SearedCasterGameTests.BEFORE_CASTER, Blocks.AIR);
        helper.assertTrue(network.push(step), "a run for the first Caster again");
        helper.assertValueEqual(waiting(casters[0]), perRun, "items in it");

        helper.getLevel().destroyBlock(helper.absolutePos(CASTER), true);
        helper.assertValueEqual(SearedCasterGameTests.dropped(helper, order(step).getFirst().getItem()), perRun, "items that dropped");
        helper.assertTrue(network.push(step), "the same run again");
        run(casters[1]);
        helper.assertValueEqual(network.takeAll(SideMode.IN_AND_OUT).stream().mapToInt(ItemStack::getCount).sum(),
                3 * step.outputs().getFirst().getCount(), "ingots of the three runs that arrived");

        helper.getLevel().destroyBlock(helper.absolutePos(SearedCasterGameTests.SECOND), true);
        helper.assertTrue(network.port.heldTools().isEmpty(), "no Caster, no tools");
        helper.assertFalse(network.push(step), "and no push");
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    /** Plays SCC's part. */
    private static final class Network {
        final List<ItemStack> handedBack = new ArrayList<>();
        final SccPort port;
        private final CasterPartBlockEntity block;

        Network(CasterPartBlockEntity block) {
            this.block = block;
            port = new SccPort(block, handedBack::addAll);
        }

        /** What a calculator would talk to at a face in {@code mode}. */
        ResourceHandler<ItemResource> view(SideMode mode) {
            SideMode before = block.sides().mode(Direction.UP);
            block.sides().setMode(BlockSides.Face.TOP, mode);
            ResourceHandler<ItemResource> plain = block.getLevel().getCapability(Capabilities.Item.BLOCK, block.getBlockPos(), Direction.UP);
            block.sides().setMode(BlockSides.Face.TOP, before);
            return port.view(plain, mode);
        }

        /** The same through an adapter to the old interface, which is how SCC calls it: a transaction for each insert. */
        IItemHandler face(SideMode mode) {
            return TransferBridge.oldItems(view(mode));
        }

        boolean push(CasterStep step) {
            return push(step, SideMode.IN_AND_OUT);
        }

        /** One run, the way SCC does it: ask, offer everything, insert everything, name the step. */
        boolean push(CasterStep step, SideMode mode) {
            return push(step, order(step), mode);
        }

        boolean push(CasterStep step, List<ItemStack> order, SideMode mode) {
            if (!port.runsStep(step.id().toString())) {
                return false;
            }
            IItemHandler face = face(mode);
            face.getSlots();
            for (boolean simulate : new boolean[] {true, false}) {
                for (ItemStack stack : order) {
                    if (!insert(face, stack, simulate).isEmpty()) {
                        return false;
                    }
                }
            }
            port.stepPushed(step.id().toString());
            return handedBack.isEmpty();
        }

        private static ItemStack insert(IItemHandler face, ItemStack stack, boolean simulate) {
            ItemStack left = stack.copy();
            for (int slot = 0; slot < face.getSlots() && !left.isEmpty(); slot++) {
                left = face.insertItem(slot, left, simulate);
            }
            return left;
        }

        /** Whether what a run of {@code step} brought is in a slot. */
        boolean shows(CasterStep step) {
            return shows(order(step).getFirst());
        }

        boolean shows(ItemStack item) {
            IItemHandler face = face(SideMode.IN_AND_OUT);
            return IntStream.range(0, face.getSlots()).anyMatch(slot -> ItemStack.isSameItem(face.getStackInSlot(slot), item));
        }

        List<ItemStack> takeAll(SideMode mode) {
            IItemHandler face = face(mode);
            return IntStream.range(0, face.getSlots()).mapToObj(slot -> face.extractItem(slot, 64, false))
                    .filter(stack -> !stack.isEmpty()).toList();
        }
    }

    private static int waiting(CasterBlockEntity caster) {
        return caster.input().getItems().stream().mapToInt(ItemStack::getCount).sum();
    }

    /** One run. Which of an ore's forms comes first is up to the tags, so tests can't count on raw iron. */
    private static List<ItemStack> order(CasterStep step) {
        CasterStep.Input first = step.inputs().getFirst();
        return step.orderFor(first.items().getFirst().copyWithCount(first.count()));
    }

    private static CasterStep iron(GameTestHelper helper, SmelteryCore core) {
        return find(helper, Items.IRON_INGOT, Items.RAW_IRON, core);
    }

    private static CasterStep find(GameTestHelper helper, Item result, Item input, @Nullable SmelteryCore core) {
        return StreamSupport.stream(CasterSteps.of(helper.getLevel().registryAccess()).all().spliterator(), false)
                .filter(step -> !step.isAlloy() && step.core() == core && step.outputs().getFirst().is(result)
                        && step.inputs().getFirst().takes(new ItemStack(input)))
                .findFirst().orElseThrow();
    }
}
