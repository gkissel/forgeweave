package dev.gkissel.forgeweave.gametest;

import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.BlockSides.Face;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.caster.SidesView;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.SearedCasterMenu;

import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.BEFORE_CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.SECOND;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.items;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.order;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.reload;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.smeltery;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.steps;

/**
 * The side settings (issue #986) on a seared Caster in the +Z wall of a smeltery, front to the south:
 * which face takes and which gives, and where Push and Pull must keep out of.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class CasterSidesGameTests {
    private static final BlockPos ABOVE_CASTER = CASTER.above();

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCasterStartsLikeAFurnace(GameTestHelper helper) {
        BlockSides sides = caster(helper).sides();
        for (Direction side : new Direction[] {Direction.UP, Direction.EAST, Direction.WEST}) {
            helper.assertValueEqual(sides.mode(side), SideMode.INPUT, "mode of " + side);
        }
        helper.assertValueEqual(sides.mode(Direction.SOUTH), SideMode.OUTPUT, "mode of the front");
        helper.assertValueEqual(sides.mode(Direction.DOWN), SideMode.OUTPUT, "mode of the bottom");
        helper.assertValueEqual(sides.mode(Direction.NORTH), SideMode.OFF, "mode of the back");
        helper.assertTrue(sides.pushes() && !sides.pulls(), "Push starts on and Pull off");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void everyFaceDoesWhatItsModeSays(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        ItemStack raw = new ItemStack(Items.RAW_IRON);
        for (Face face : Face.values()) {
            Direction side = face.toward(Direction.SOUTH);
            for (SideMode mode : SideMode.values()) {
                String what = face + " on " + mode;
                caster.sides().setMode(face, mode);
                caster.output().setItem(0, new ItemStack(Items.IRON_INGOT));
                IItemHandler items = items(helper, CASTER, side);
                IFluidHandler fluid = fluid(helper, side);
                helper.assertValueEqual(items == null, mode == SideMode.OFF, "no item handler: " + what);
                helper.assertValueEqual(fluid != null, mode.gives(), "leftover fluid on offer: " + what);
                if (items == null) {
                    continue;
                }
                helper.assertValueEqual(takes(items, raw), mode.accepts(), "takes raw iron: " + what);
                helper.assertValueEqual(gives(items), mode.gives(), "gives the ingot: " + what);
            }
        }
        helper.succeed();
    }

    /** CC:Tweaked asks without a side, so a computer has to get by whatever the faces are set to. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCallerWithoutASideMovesItemsAndLeftovers(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        for (Face face : Face.values()) {
            caster.sides().setMode(face, SideMode.OFF);
        }
        IItemHandler items = items(helper, CASTER, null);
        helper.assertValueEqual(items.getSlots(), 18, "slots, so input and output but not the casts");
        helper.assertFalse(takes(items, new ItemStack(Items.STICK)), "takes a stick, which nothing casts");
        helper.assertTrue(items.insertItem(0, new ItemStack(Items.RAW_IRON, 2), false).isEmpty(), "raw iron goes in");
        helper.assertTrue(items.extractItem(0, 64, true).isEmpty(), "the input doesn't come back out");
        run(caster);
        helper.assertTrue(items.extractItem(9, 64, false).is(Items.IRON_INGOT), "the default cast's ingots come out");
        helper.assertTrue(caster.output().isEmpty(), "and none stay behind");

        caster.leftovers().fill(new FluidStack(ForgeweaveFluids.IRON.still().get(), 100), IFluidHandler.FluidAction.EXECUTE);
        IFluidHandler fluid = fluid(helper, null);
        helper.assertValueEqual(fluid.drain(100, IFluidHandler.FluidAction.EXECUTE).getAmount(), 100, "mB drained");
        helper.assertTrue(caster.leftovers().fluids().isEmpty(), "no leftovers stay behind");
        helper.succeed();
    }

    /** A pipe tries a move by making it and taking it back, so an aborted one must leave no trace at all. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAbortedTransactionLeavesNoTrace(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        // 9 of 12 ingots melt at once. That is two gears, and the ninth ingot waits for the other three.
        caster.rack().setItem(1, ForgeweaveItems.CAST_GEAR.toStack());
        order(helper, caster, new ItemStack(Items.IRON_INGOT, 12), CastTarget.of(ForgeweaveItems.CAST_GEAR.get()));
        do {
            caster.workTick();
        } while (caster.batch() != null);
        helper.assertTrue(caster.saveWithoutMetadata(helper.getLevel().registryAccess()).contains("reserved"), "metal is set aside for the third gear");
        caster.output().clearContent();
        order(helper, caster, new ItemStack(Items.RAW_IRON, 5), CastTarget.of(ForgeweaveItems.CAST_INGOT.get()));
        order(helper, caster, new ItemStack(Items.RAW_IRON, 3), CastTarget.DEFAULT);
        caster.output().setItem(4, new ItemStack(Items.IRON_INGOT, 10));
        caster.leftovers().fill(new FluidStack(ForgeweaveFluids.GOLD.still().get(), 100), IFluidHandler.FluidAction.EXECUTE);
        int metal = caster.leftovers().getFluidAmount();
        BlockPos at = helper.absolutePos(CASTER);
        helper.getLevel().getBlockTicks().clearArea(new BoundingBox(at));
        CompoundTag before = caster.saveWithoutMetadata(helper.getLevel().registryAccess());
        ResourceHandler<ItemResource> items = helper.getLevel().getCapability(Capabilities.Item.BLOCK, at, null);
        ResourceHandler<FluidResource> fluids = helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, at, null);
        ItemResource raw = ItemResource.of(Items.RAW_IRON);
        FluidResource gold = FluidResource.of(ForgeweaveFluids.GOLD.still().get());
        try (Transaction outer = Transaction.openRoot()) {
            helper.assertValueEqual(items.insert(raw, 80, outer), 80, "raw iron taken in the transaction");
            helper.assertValueEqual(items.extract(ItemResource.of(Items.IRON_INGOT), 4, outer), 4, "ingots given");
            helper.assertValueEqual(fluids.extract(FluidResource.of(ForgeweaveFluids.IRON.still().get()), 1000, outer), 0, "mB of the metal set aside");
            try (Transaction inner = Transaction.open(outer)) {
                helper.assertValueEqual(items.extract(ItemResource.of(Items.IRON_INGOT), 64, inner), 6, "the other ingots");
                helper.assertValueEqual(fluids.extract(gold, 1000, inner), 100, "mB drained");
            }
            helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 6, "ingots after the inner abort");
            helper.assertValueEqual(caster.leftovers().getFluidAmount(), metal, "mB after the inner abort");
        }
        helper.assertValueEqual(caster.saveWithoutMetadata(helper.getLevel().registryAccess()), before, "contents after the abort");
        helper.assertFalse(helper.getLevel().getBlockTicks().hasScheduledTick(at, ForgeweaveBlocks.SEARED_CASTER.get()),
                "an aborted transaction wakes the Caster");

        try (Transaction transaction = Transaction.openRoot()) {
            items.insert(raw, 80, transaction);
            items.extract(ItemResource.of(Items.IRON_INGOT), 4, transaction);
            fluids.extract(gold, 30, transaction);
            transaction.commit();
        }
        helper.assertValueEqual(count(caster.input(), Items.RAW_IRON), 88, "raw iron after the commit");
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 6, "ingots after the commit");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), metal - 30, "mB after the commit");
        helper.assertTrue(helper.getLevel().getBlockTicks().hasScheduledTick(at, ForgeweaveBlocks.SEARED_CASTER.get()),
                "a committed one doesn't wake it");
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.OMINOUS_TRIAL_KEY), 1, "gears for the order that was half done");
        helper.succeed();
    }

    /** Vanilla's own hoppers go through the item capability too. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void hoppersFeedAndEmptyACasterWithoutLosingAnything(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        caster.sides().setPushes(false);
        helper.setBlock(ABOVE_CASTER, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        helper.getBlockEntity(ABOVE_CASTER, HopperBlockEntity.class).setItem(0, new ItemStack(Items.RAW_IRON, 4));
        helper.setBlock(CASTER.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.SOUTH));
        HopperBlockEntity below = helper.getBlockEntity(CASTER.below(), HopperBlockEntity.class);
        helper.succeedWhen(() -> {
            run(caster); // melting one raw iron takes 46 seconds, so don't wait for its own ticks
            helper.assertValueEqual(below.countItem(Items.IRON_INGOT), 6, "ingots in the hopper below");
            helper.assertTrue(caster.input().isEmpty() && caster.output().isEmpty() && caster.batch() == null
                    && caster.leftovers().fluids().isEmpty(), "nothing left inside");
        });
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aPipeHearsAboutANewModeAndATurnedBlock(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        int[] told = {0};
        BlockCapabilityCache<ResourceHandler<ItemResource>, Direction> pipe = BlockCapabilityCache.create(Capabilities.Item.BLOCK,
                helper.getLevel(), helper.absolutePos(CASTER), Direction.SOUTH, () -> true, () -> told[0]++);
        helper.assertTrue(gives9(TransferBridge.oldItems(pipe.getCapability())), "the front gives");
        caster.sides().setMode(Face.FRONT, SideMode.OFF);
        helper.assertValueEqual(told[0], 1, "calls after the change");
        helper.assertTrue(pipe.getCapability() == null, "the pipe's old handler is gone");

        // Front to the east now, so the south side is the block's left.
        helper.setBlock(CASTER, helper.getBlockState(CASTER).setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        helper.assertTrue(told[0] >= 1 && pipe.getCapability() != null && !gives9(TransferBridge.oldItems(pipe.getCapability())), "that side only takes");
        helper.assertTrue(items(helper, CASTER, Direction.EAST) == null, "the closed front turned with the block");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theSettingsTurnWithTheBlockAndSurviveAReload(GameTestHelper helper) {
        BlockSides sides = caster(helper).sides();
        sides.setMode(Face.LEFT, SideMode.OFF);
        sides.setMode(Face.RIGHT, SideMode.IN_AND_OUT);
        sides.setPulls(true);
        sides.setPushes(false);
        helper.assertValueEqual(sides.mode(Direction.WEST), SideMode.OFF, "left of a front to the south");
        helper.assertValueEqual(sides.mode(Direction.EAST), SideMode.IN_AND_OUT, "right of a front to the south");

        helper.setBlock(CASTER, helper.getBlockState(CASTER).setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
        sides = reload(helper, CASTER).sides();
        helper.assertValueEqual(sides.mode(Direction.NORTH), SideMode.OFF, "left of a front to the west");
        helper.assertValueEqual(sides.mode(Direction.SOUTH), SideMode.IN_AND_OUT, "right of a front to the west");
        helper.assertValueEqual(sides.mode(Direction.WEST), SideMode.OUTPUT, "the front itself");
        helper.assertTrue(sides.pulls() && !sides.pushes(), "Pull and Push after the reload");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void pullTakesOnlyWhatItCanCastAndOnlyThroughInputFaces(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        Container above = chest(helper, ABOVE_CASTER, new ItemStack(Items.STICK, 5), new ItemStack(Items.RAW_IRON, 2));
        Container front = chest(helper, BEFORE_CASTER, new ItemStack(Items.RAW_GOLD, 2));
        caster.sides().setMode(Face.FRONT, SideMode.IN_AND_OUT);
        caster.sides().setPushes(false);
        caster.workTick();
        helper.assertTrue(caster.input().isEmpty() && caster.batch() == null, "Pull is off");

        caster.sides().setPulls(true);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots from the chest on top");
        helper.assertValueEqual(above.countItem(Items.STICK), 5, "sticks left where they were");
        helper.assertValueEqual(front.countItem(Items.RAW_GOLD), 2, "raw gold behind a face that also gives");
        helper.succeed();
    }

    /** The chest doesn't tell anyone it was filled, so the Caster has to look by itself. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void aPullingCasterNoticesAChestFillingUp(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        Container above = chest(helper, ABOVE_CASTER);
        caster.sides().setPulls(true);
        helper.runAfterDelay(30, () -> above.setItem(4, new ItemStack(Items.RAW_IRON, 2)));
        helper.succeedWhen(() -> helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots"));
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void pushFillsEveryFaceThatGives(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        Container front = chest(helper, BEFORE_CASTER);
        Container above = chest(helper, ABOVE_CASTER);
        caster.sides().setPushes(false);
        order(helper, caster, new ItemStack(Items.RAW_IRON, 2), CastTarget.DEFAULT);
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots kept while Push is off");

        caster.sides().setPushes(true);
        caster.workTick();
        helper.assertValueEqual(front.countItem(Items.IRON_INGOT), 3, "ingots in front");
        for (int slot = 0; slot < front.getContainerSize(); slot++) {
            front.setItem(slot, new ItemStack(Items.STICK, 64));
        }
        caster.sides().setMode(Face.TOP, SideMode.OUTPUT);
        caster.output().setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        helper.runAfterDelay(SearedCasterBlockEntity.RECHECK_INTERVAL_TICKS + 5, () -> {
            helper.assertValueEqual(above.countItem(Items.IRON_INGOT), 7, "ingots on top once the front is full");
            helper.succeed();
        });
    }

    /** A chute would take the ingots back into the melt, and a second Caster would cast them again. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void nothingIsPushedIntoItsOwnMultiblock(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        for (Block neighbour : new Block[] {ForgeweaveBlocks.SEARED_CHUTE.get(),
                ForgeweaveBlocks.SEARED_CASTER.get()}) {
            helper.setBlock(SECOND, neighbour.defaultBlockState());
            SearedCasterGameTests.core(helper).updateStructure();
            helper.assertTrue(SearedCasterGameTests.core(helper).isFormed(), "the wall still stands");
            if (helper.getLevel().getBlockEntity(helper.absolutePos(SECOND)) instanceof SearedCasterBlockEntity other) {
                other.rack().setDefault(CastRack.BASIN);
                other.output().setItem(0, new ItemStack(Items.RAW_IRON, 9));
                other.sides().setMode(Face.LEFT, SideMode.IN_AND_OUT);
                other.sides().setMode(Face.RIGHT, SideMode.IN_AND_OUT);
                other.sides().setMode(Face.BACK, SideMode.IN_AND_OUT);
            }
            helper.assertTrue(items(helper, SECOND, Direction.WEST) != null, "there is a handler to stay out of: " + neighbour);
            caster.output().setItem(0, new ItemStack(Items.IRON_INGOT, 5));
            caster.sides().setMode(Face.RIGHT, SideMode.OUTPUT);
            caster.workTick();
            helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 5, "ingots kept beside " + neighbour);

            caster.sides().setMode(Face.RIGHT, SideMode.INPUT);
            caster.sides().setPulls(true);
            caster.workTick();
            helper.assertTrue(caster.input().isEmpty() && caster.batch() == null, "nothing pulled out of " + neighbour);
            caster.sides().setPulls(false);
        }
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void nothingIsPushedIntoAHopperThatPointsHere(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        helper.setBlock(BEFORE_CASTER, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.NORTH)
                .setValue(HopperBlock.ENABLED, false));
        caster.output().setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        caster.workTick();
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 5, "ingots kept from a hopper that feeds the Caster");

        helper.setBlock(BEFORE_CASTER, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        caster.workTick();
        helper.assertTrue(caster.output().isEmpty(), "one that points elsewhere takes them");
        helper.succeed();
    }

    /** The way an AE2 pattern provider uses it: it inserts through the face its results come back out of. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void oneFaceCanTakeItemsAndPushTheResults(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        Container front = chest(helper, BEFORE_CASTER);
        caster.sides().setMode(Face.FRONT, SideMode.IN_AND_OUT);
        caster.sides().setPulls(true);
        IItemHandler face = items(helper, CASTER, Direction.SOUTH);
        helper.assertValueEqual(face.insertItem(0, new ItemStack(Items.RAW_IRON, 2), false).getCount(), 0, "raw iron refused");
        run(caster);
        helper.assertValueEqual(front.countItem(Items.IRON_INGOT), 3, "ingots pushed back through the same face");
        steps(caster, 10);
        helper.assertValueEqual(front.countItem(Items.IRON_INGOT), 3, "ingots a moment later, not pulled in again");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theButtonsStepThroughTheModes(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        BlockSides sides = caster.sides();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SearedCasterMenu menu = (SearedCasterMenu) caster.createMenu(1, player.getInventory(), player);

        press(menu, player, Face.TOP.ordinal());
        helper.assertValueEqual(sides.mode(Face.TOP), SideMode.OUTPUT, "a left click goes on");
        press(menu, player, BlockSides.PREVIOUS_BUTTON + Face.TOP.ordinal());
        press(menu, player, BlockSides.PREVIOUS_BUTTON + Face.TOP.ordinal());
        helper.assertValueEqual(sides.mode(Face.TOP), SideMode.OFF, "a right click goes back");
        press(menu, player, BlockSides.PREVIOUS_BUTTON + Face.TOP.ordinal());
        helper.assertValueEqual(sides.mode(Face.TOP), SideMode.IN_AND_OUT, "and around");

        helper.assertTrue(sides.facesInside(Face.BACK) && !sides.facesInside(Face.FRONT), "only the back looks inside");
        press(menu, player, Face.BACK.ordinal());
        helper.assertValueEqual(sides.mode(Face.BACK), SideMode.OFF, "the face inside can't be set");

        press(menu, player, BlockSides.PULL_BUTTON);
        press(menu, player, BlockSides.PUSH_BUTTON);
        helper.assertTrue(sides.pulls() && !sides.pushes(), "both switches");

        // What vanilla asks before it hands a click on.
        BlockPos at = helper.absolutePos(CASTER);
        player.setPos(at.getX(), at.getY(), at.getZ());
        helper.assertTrue(menu.stillValid(player), "a player next to it may click");
        player.setPos(at.getX() + 9, at.getY(), at.getZ());
        helper.assertFalse(menu.stillValid(player), "one nine blocks away may not");
        helper.succeed();
    }

    /** What the panel draws, after the trip to the client. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void thePanelKnowsTheSettingsAndTheNeighbours(GameTestHelper helper) {
        SearedCasterBlockEntity caster = caster(helper);
        chest(helper, BEFORE_CASTER);
        caster.sides().setMode(Face.TOP, SideMode.IN_AND_OUT);
        caster.sides().setPulls(true);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(),
                ConnectionType.NEOFORGE);
        CasterView.STREAM_CODEC.encode(buf, caster.view());
        SidesView view = CasterView.STREAM_CODEC.decode(buf).sides();
        helper.assertValueEqual(buf.readableBytes(), 0, "bytes left over");
        for (Face face : Face.values()) {
            helper.assertValueEqual(view.mode(face), caster.sides().mode(face), "mode of " + face);
            helper.assertValueEqual(view.isInside(face), face == Face.BACK, face + " faces the inside");
        }
        helper.assertTrue(view.pull() && view.push(), "both switches are on");
        helper.assertTrue(view.block() == helper.getBlockState(CASTER), "the block's own state, for its front");
        helper.assertValueEqual(view.neighbour(Face.FRONT), Blocks.BARREL.getName(), "neighbour in front");
        helper.assertTrue(view.neighbour(Face.TOP).getString().isEmpty(), "nothing on top");
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    private static SearedCasterBlockEntity caster(GameTestHelper helper) {
        return smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
    }

    private static void press(SearedCasterMenu menu, Player player, int button) {
        menu.clickMenuButton(player, SearedCasterMenu.SIDES_BUTTON + button);
    }

    private static Container chest(GameTestHelper helper, BlockPos pos, ItemStack... stacks) {
        helper.setBlock(pos, Blocks.BARREL);
        Container chest = helper.getBlockEntity(pos, BarrelBlockEntity.class);
        for (int slot = 0; slot < stacks.length; slot++) {
            chest.setItem(slot, stacks[slot]);
        }
        return chest;
    }

    /** The leftovers as a pipe sees them, through the transfer API. */
    static IFluidHandler fluid(GameTestHelper helper, Direction side) {
        ResourceHandler<FluidResource> handler =
                helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, helper.absolutePos(CASTER), side);
        return handler == null ? null : IFluidHandler.of(handler);
    }

    private static boolean takes(IItemHandler items, ItemStack stack) {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            if (items.insertItem(slot, stack, true).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean gives(IItemHandler items) {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            if (!items.extractItem(slot, 1, true).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Whether a handler is one that only shows the nine output slots. */
    private static boolean gives9(IItemHandler items) {
        return items.getSlots() == 9 && !items.isItemValid(0, new ItemStack(Items.RAW_IRON));
    }
}
