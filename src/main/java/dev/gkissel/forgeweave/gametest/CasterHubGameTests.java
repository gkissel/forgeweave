package dev.gkissel.forgeweave.gametest;

import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.BEFORE_CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.INGOT;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.LOOSE_BRICK;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.RAW_IRON_STANDARD;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.SECOND;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.clear;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.dropped;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.ingots;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.iron;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.items;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.lightUp;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.rawIronInside;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.reload;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.steps;

import java.util.Collections;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.compat.rs2.AutocrafterItems;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;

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
import dev.gkissel.forgeweave.block.CasterHubBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterHubView;
import dev.gkissel.forgeweave.caster.CasterOutput;
import dev.gkissel.forgeweave.caster.IngredientOrder;
import dev.gkissel.forgeweave.caster.PatternOrder;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.CasterHubMenu;
import dev.gkissel.forgeweave.menu.SearedCasterMenu;

/**
 * The Caster Hub (issue #986) in real multiblocks: who gets the work, and that no item is lost or copied
 * whatever happens to the Hub or to a Caster in the middle of a batch.
 *
 * <p>The rig is {@link SearedCasterGameTests}' smeltery with the Hub beside its two Casters.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class CasterHubGameTests {
    private static final BlockPos HUB = CASTER.west();
    private static final BlockPos BEFORE_HUB = HUB.south();
    /** A Hub's own slots start with the one items go in through. */
    private static final int INPUTS = 1;

    // ------------------------------------------------------------------ where it fits

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void allThreeMultiblocksTakeAHub(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        helper.assertValueEqual(hub(helper).casters(), List.of(casters), "Casters in the smeltery");
        helper.assertTrue(give(helper, new ItemStack(Items.RAW_IRON)).isEmpty(), "a smeltery's Hub takes raw iron");

        clear(helper);
        SearedFurnaceGameTests.buildFurnace(helper, 3, 3, 1);
        SearedCasterBlockEntity inFurnace = SearedCasterGameTests.placeCaster(helper, CASTER, Direction.SOUTH);
        placeHub(helper, HUB, Direction.SOUTH);
        SearedFurnaceGameTests.placeController(helper);
        helper.assertValueEqual(hub(helper).casters(), List.of(inFurnace), "Casters in the furnace");
        helper.assertTrue(give(helper, new ItemStack(Items.RAW_IRON)).isEmpty(), "a furnace's Hub takes raw iron");

        clear(helper);
        SearedReservoirGameTests.buildReservoir(helper, 3, 3, 1);
        SearedCasterBlockEntity inReservoir = SearedCasterGameTests.placeCaster(helper, CASTER, Direction.SOUTH);
        placeHub(helper, HUB, Direction.SOUTH);
        SearedReservoirGameTests.placeController(helper);
        helper.assertValueEqual(hub(helper).casters(), List.of(inReservoir), "Casters in the reservoir");
        helper.assertValueEqual(give(helper, new ItemStack(Items.RAW_IRON)).getCount(), 1, "raw iron nothing there can melt");
        inReservoir.output().add(new ItemStack(Items.IRON_INGOT), 3);
        helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 3, "ingots out of a reservoir's Hub");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void itSaysWhatIsMissing(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        SmelteryGameTests.buildWalls(helper, 3, 3, 1);
        CasterHubBlockEntity hub = placeHub(helper, HUB, Direction.SOUTH);
        assertStatus(helper, hub.view(player), "no_structure");
        lightUp(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        assertStatus(helper, hub.view(player), "no_casters");
        helper.assertValueEqual(give(helper, new ItemStack(Items.RAW_IRON)).getCount(), 1, "raw iron nobody took");
        helper.assertFalse(hub.overlay(helper.getLevel().registryAccess()).isEmpty(), "Jade says so too");
        helper.succeed();
    }

    // ------------------------------------------------------------------ who gets what

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anItemOnlyGoesWhereItCanBeCast(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        casters[0].rack().setItem(0, ItemStack.EMPTY);
        casters[0].rack().setDefault(0);
        helper.assertValueEqual(give(helper, new ItemStack(Items.STICK, 5)).getCount(), 5, "sticks nobody took");
        helper.assertFalse(items(helper, HUB, Direction.UP).isItemValid(0, new ItemStack(Items.STICK)), "a stick is not valid");
        helper.assertTrue(items(helper, HUB, Direction.UP).isItemValid(0, new ItemStack(Items.RAW_IRON)), "raw iron is");
        helper.assertTrue(give(helper, new ItemStack(Items.RAW_IRON, 5)).isEmpty(), "the Caster with a cast takes it");
        helper.assertValueEqual(rawIronInside(casters[1]), 5, "raw iron in the Caster with an ingot cast");
        helper.assertTrue(items(helper, HUB, Direction.UP).getStackInSlot(0).isEmpty(), "the Hub itself holds nothing");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void evenlySharesAndFillFirstFills(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        for (int time = 0; time < 4; time++) {
            give(helper, new ItemStack(Items.RAW_IRON, 8));
        }
        helper.assertValueEqual(rawIronInside(casters[0]), 16, "raw iron in the first Caster, shared evenly");
        helper.assertValueEqual(rawIronInside(casters[1]), 16, "raw iron in the second Caster, shared evenly");

        hub(helper).setFillsFirst(true);
        for (int time = 0; time < 9; time++) {
            helper.assertTrue(give(helper, new ItemStack(Items.RAW_IRON, 64)).isEmpty(), "there is room for all of it");
        }
        helper.assertValueEqual(rawIronInside(casters[0]), 9 * 64, "raw iron in the first Caster, which is full");
        helper.assertValueEqual(rawIronInside(casters[1]), 32, "raw iron in the second Caster, which got the rest");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aCasterThatStandsStillIsAskedLast(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        helper.setBlock(BEFORE_CASTER, Blocks.REDSTONE_BLOCK);
        steps(casters[0], 1);
        steps(casters[1], 1);
        for (int time = 0; time < 3; time++) {
            give(helper, new ItemStack(Items.RAW_IRON, 8));
        }
        helper.assertValueEqual(rawIronInside(casters[0]), 0, "raw iron in the Caster redstone holds");
        helper.assertValueEqual(rawIronInside(casters[1]), 24, "raw iron in the other one");
        helper.succeed();
    }

    /** Shared by load alone, the cobalt would end up in one Alloy Caster and the ardite in the other. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void bothMetalsOfAnAlloyMeetInOneCaster(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 1);
        AlloyCasterBlockEntity[] casters = {AlloyCasterGameTests.placeCaster(helper, CASTER, Direction.SOUTH),
                AlloyCasterGameTests.placeCaster(helper, SECOND, Direction.SOUTH)};
        placeHub(helper, HUB, Direction.SOUTH);
        lightUp(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        for (int time = 0; time < 2; time++) {
            helper.assertTrue(give(helper, AlloyCasterGameTests.cobalt(4)).isEmpty(), "cobalt goes in");
            helper.assertTrue(give(helper, AlloyCasterGameTests.ardite(4)).isEmpty(), "ardite goes in");
        }
        run(casters);
        for (AlloyCasterBlockEntity caster : casters) {
            helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_MANYULLYN.get()), 4, "manyullyn from each");
        }
        helper.assertValueEqual(takeAll(helper, HUB, ForgeweaveItems.INGOT_MANYULLYN.get()), 8, "manyullyn out of the Hub");
        helper.succeed();
    }

    /** Raw iron is nothing to a Caster set to manyullyn, and cobalt beside waiting ardite belongs to it. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void bothKindsOfCasterWorkBehindOneHub(GameTestHelper helper) {
        Mixed rig = mixed(helper);
        give(helper, new ItemStack(Items.RAW_IRON, 2));
        give(helper, AlloyCasterGameTests.ardite(3));
        helper.assertValueEqual(rawIronInside(rig.seared), 2, "raw iron in the seared Caster");
        helper.assertValueEqual(count(rig.alloy.input(), ForgeweaveItems.INGOT_ARDITE.get()), 3, "ardite in the Alloy Caster");
        give(helper, AlloyCasterGameTests.cobalt(3));
        helper.assertValueEqual(count(rig.alloy.input(), ForgeweaveItems.INGOT_COBALT.get()), 3, "cobalt in the Alloy Caster");
        run(rig.seared, rig.alloy);
        helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 3, "iron ingots out of the Hub");
        helper.assertValueEqual(takeAll(helper, HUB, ForgeweaveItems.INGOT_MANYULLYN.get()), 3, "manyullyn out of the Hub");
        helper.succeed();
    }

    // ------------------------------------------------------------------ orders

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anOrderGoesWholeToOneCaster(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        CasterHubBlockEntity hub = hub(helper);
        List<ItemStack> tooMuch = Collections.nCopies(10, new ItemStack(Items.RAW_IRON, 64));
        helper.assertFalse(hub.accept(tooMuch, AlloyCasterGameTests.ingotCast(), null, false), "ten stacks fit in both, but not in one");
        helper.assertValueEqual(rawIronInside(casters), 0, "raw iron taken from a refused order");
        helper.assertFalse(hub.accept(List.of(), AlloyCasterGameTests.ingotCast(), null, false), "an empty order");
        helper.assertFalse(hub.accept(List.of(new ItemStack(Items.RAW_IRON)), CastTarget.of(ForgeweaveItems.CAST_GEAR.get()), null,
                false), "an order for a cast nobody has");
        helper.assertTrue(hub.accept(List.of(new ItemStack(Items.RAW_IRON, 9)), AlloyCasterGameTests.ingotCast(), null, true), "room for nine");
        helper.assertValueEqual(rawIronInside(casters), 0, "raw iron taken while only asking");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        assertStatus(helper, hub.view(player), "no_orders");
        for (int orders = 1; orders <= 2; orders++) {
            helper.assertTrue(hub.accept(List.of(new ItemStack(Items.RAW_IRON, 9)), AlloyCasterGameTests.ingotCast(), null, false), "an order");
            assertStatus(helper, hub.view(player), orders == 1 ? "one_order" : "orders");
        }
        helper.assertValueEqual(rawIronInside(casters[0]), 9, "raw iron in the first Caster");
        helper.assertValueEqual(rawIronInside(casters[1]), 9, "raw iron in the second Caster");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAlloyOrderNeedsAnAlloyCaster(GameTestHelper helper) {
        Mixed rig = mixed(helper);
        CasterHubBlockEntity hub = hub(helper);
        CastTarget ingots = AlloyCasterGameTests.ingotCast();
        List<ItemStack> metals = List.of(AlloyCasterGameTests.cobalt(4), AlloyCasterGameTests.ardite(4));
        helper.assertFalse(hub.accept(List.of(AlloyCasterGameTests.cobalt(4)), ingots, AlloyCasterGameTests.MANYULLYN, false),
                "an order without its ardite");
        helper.assertTrue(hub.accept(metals, ingots, AlloyCasterGameTests.MANYULLYN, false), "an order for manyullyn");
        helper.assertTrue(hub.accept(metals, ingots, null, false), "an order for plain ingots");
        helper.assertTrue(rig.alloy.input().getItems().stream().mapToInt(ItemStack::getCount).sum() == 8
                && rig.seared.input().getItems().stream().mapToInt(ItemStack::getCount).sum() == 8, "each went to its own kind");
        run(rig.seared, rig.alloy);
        helper.assertValueEqual(takeAll(helper, HUB, ForgeweaveItems.INGOT_MANYULLYN.get()), 4, "manyullyn");
        helper.assertValueEqual(takeAll(helper, HUB, ForgeweaveItems.INGOT_COBALT.get()), 4, "cobalt");
        helper.succeed();
    }

    /** What AE2 hands over: the Hub shares patterns out like any other order, and only among Casters that can make them. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void patternsAreSharedLikeEverythingElse(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        PatternOrder ingots = new PatternOrder(List.of(new ItemStack(Items.RAW_IRON, 2)), List.of(new ItemStack(Items.IRON_INGOT, 3)));
        for (int time = 0; time < 4; time++) {
            helper.assertTrue(ingots.placeIn(hub(helper)), "an order for ingots");
        }
        helper.assertValueEqual(rawIronInside(casters[0]), 4, "raw iron in the first Caster, shared evenly");
        helper.assertValueEqual(rawIronInside(casters[1]), 4, "raw iron in the second Caster, shared evenly");

        hub(helper).setFillsFirst(true);
        helper.assertTrue(ingots.placeIn(hub(helper)) && ingots.placeIn(hub(helper)), "two more orders");
        helper.assertValueEqual(rawIronInside(casters[0]), 8, "raw iron in the first Caster, filled first");
        helper.setBlock(BEFORE_CASTER, Blocks.REDSTONE_BLOCK);
        helper.assertTrue(ingots.placeIn(hub(helper)), "one more order while redstone holds the first Caster");
        helper.assertValueEqual(rawIronInside(casters[1]), 6, "raw iron in the second Caster, the only one that can start");

        PatternOrder gear = new PatternOrder(List.of(new ItemStack(Items.IRON_INGOT, 4)), List.of(new ItemStack(Items.OMINOUS_TRIAL_KEY)));
        helper.assertFalse(gear.placeIn(hub(helper)), "a gear without its cast");
        casters[1].rack().setItem(1, ForgeweaveItems.CAST_GEAR.toStack());
        helper.assertTrue(gear.placeIn(hub(helper)), "a gear with the cast on one rack");
        helper.setBlock(BEFORE_CASTER, Blocks.AIR);
        run(casters);
        helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 21, "ingots for 7 orders");
        helper.assertValueEqual(takeAll(helper, HUB, Items.OMINOUS_TRIAL_KEY), 1, "gears");
        helper.succeed();
    }

    /** What Refined Storage hands over names no result, so all Casters behind a Hub have to agree on one. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theTopmostCasterDecidesForAll(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        casters[1].rack().setItem(1, ForgeweaveItems.CAST_GEAR.toStack());
        casters[1].rack().setDefault(1);
        IngredientOrder order = new IngredientOrder(List.of(new ItemStack(Items.IRON_INGOT, 4)));
        for (int time = 0; time < 2; time++) {
            helper.assertTrue(order.placeIn(hub(helper), true) && order.placeIn(hub(helper), false), "an order");
        }
        for (SearedCasterBlockEntity caster : casters) {
            helper.assertValueEqual(count(caster.input(), Items.IRON_INGOT), 4, "iron ingots in each Caster");
        }
        helper.setBlock(BEFORE_CASTER, Blocks.REDSTONE_BLOCK);
        helper.assertTrue(order.placeIn(hub(helper), false), "an order while the first Caster can't take it");
        helper.assertFalse(hub(helper).isDone(), "it isn't done yet");
        helper.setBlock(BEFORE_CASTER, Blocks.AIR);
        run(casters);
        helper.assertFalse(hub(helper).isDone(), "the results are still there");
        helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 12, "ingots, although one Caster would have made gears");
        helper.assertTrue(hub(helper).isDone(), "it is done");
        helper.succeed();
    }

    /** The seared Caster is idle too and could cast an ingot of each, which nobody means. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void metalsOfAnAlloyAreNotCastApart(GameTestHelper helper) {
        Mixed rig = mixed(helper);
        PatternOrder pattern = new PatternOrder(List.of(AlloyCasterGameTests.cobalt(1), AlloyCasterGameTests.ardite(1)),
                List.of(ForgeweaveItems.INGOT_MANYULLYN.toStack()));
        IngredientOrder items = new IngredientOrder(pattern.inputs());
        for (int time = 0; time < 2; time++) {
            helper.assertTrue(pattern.placeIn(hub(helper)), "an order for manyullyn");
            helper.assertTrue(items.placeIn(hub(helper), false), "cobalt and ardite");
        }
        helper.assertTrue(rig.seared.input().isEmpty(), "none of it went to the seared Caster");
        run(rig.seared, rig.alloy);
        helper.assertValueEqual(takeAll(helper, HUB, ForgeweaveItems.INGOT_MANYULLYN.get()), 4, "manyullyn");

        helper.getLevel().destroyBlock(helper.absolutePos(SECOND), true);
        helper.assertFalse(pattern.placeIn(hub(helper)), "manyullyn without an Alloy Caster");
        helper.assertFalse(items.placeIn(hub(helper), true) || items.placeIn(hub(helper), false), "nor its metals");
        helper.assertTrue(new IngredientOrder(List.of(AlloyCasterGameTests.cobalt(1))).placeIn(hub(helper), false), "cobalt alone is fine");
        helper.succeed();
    }

    /** One transaction is one order for one Caster, however many kinds it brings. Reinforced deepslate stands in for the Autocrafter. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    @SuppressWarnings("removal")
    public static void anAutocrafterOrdersThroughAHub(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(BEFORE_HUB.getCenter()));
        Mixed rig = mixed(helper);
        BlockPos at = helper.absolutePos(HUB);
        ResourceHandler<ItemResource> before = helper.getLevel().getCapability(Capabilities.Item.BLOCK, at, Direction.SOUTH);
        helper.setBlock(BEFORE_HUB, Blocks.REINFORCED_DEEPSLATE);
        ResourceHandler<ItemResource> door = helper.getLevel().getCapability(Capabilities.Item.BLOCK, at, Direction.SOUTH);
        helper.assertTrue(door instanceof AutocrafterItems && !(before instanceof AutocrafterItems), "only an Autocrafter finds the door for orders");
        List<BlockPos> blocks = List.of(HUB, CASTER, SECOND);
        List<CompoundTag> empty = saved(helper, blocks);
        for (boolean commit : new boolean[] {false, true}) {
            try (Transaction transaction = Transaction.openRoot()) {
                helper.assertValueEqual(door.insert(ItemResource.of(ForgeweaveItems.INGOT_COBALT.get()), 4, transaction), 4, "cobalt taken");
                helper.assertValueEqual(door.insert(ItemResource.of(ForgeweaveItems.INGOT_ARDITE.get()), 4, transaction), 4, "ardite taken");
                if (commit) {
                    transaction.commit();
                }
            }
            if (!commit) {
                helper.assertValueEqual(saved(helper, blocks), empty, "contents after the abort");
                helper.assertFalse(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "nothing has gone in yet");
            }
        }
        helper.assertTrue(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "an order that went in must grant it");
        helper.assertFalse(door.getResource(0).isEmpty(), "it has something to do");
        run(rig.seared, rig.alloy);
        helper.assertValueEqual(takeAll(helper, HUB, ForgeweaveItems.INGOT_MANYULLYN.get()), 4, "manyullyn");
        helper.assertTrue(door.getResource(0).isEmpty(), "it is done");
        helper.succeed();
    }

    // ------------------------------------------------------------------ nothing lost, nothing doubled

    /** Until every Caster is full. A pipe takes out of its source what the simulation promised. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void whatItPromisesIsWhatItTakes(GameTestHelper helper) {
        Mixed rig = mixed(helper);
        IItemHandler top = items(helper, HUB, Direction.UP);
        ItemStack[] kinds = {new ItemStack(Items.RAW_IRON, 37), AlloyCasterGameTests.cobalt(64), AlloyCasterGameTests.ardite(50)};
        int taken = 0;
        for (int time = 0; time < 60; time++) {
            ItemStack stack = kinds[time % kinds.length].copy();
            int offered = stack.getCount();
            int promised = top.insertItem(0, stack, true).getCount();
            int left = top.insertItem(0, stack, false).getCount();
            helper.assertValueEqual(left, promised, "items left of offer " + time);
            helper.assertValueEqual(stack.getCount(), offered, "the caller's own stack");
            taken += offered - left;
        }
        int inside = rig.seared.input().getItems().stream().mapToInt(ItemStack::getCount).sum()
                + rig.alloy.input().getItems().stream().mapToInt(ItemStack::getCount).sum();
        helper.assertValueEqual(inside, taken, "items inside the Casters");
        helper.assertTrue(top.insertItem(0, new ItemStack(Items.RAW_IRON, 64), false).getCount() == 64, "it is full by now");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void breakingAnythingMidBatchLosesNothing(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        give(helper, new ItemStack(Items.RAW_IRON, 20));
        give(helper, new ItemStack(Items.RAW_IRON, 20));
        steps(casters[0], 5);
        steps(casters[1], 5);
        helper.assertTrue(casters[0].batch() != null && casters[1].batch() != null, "both are melting");

        helper.getLevel().destroyBlock(helper.absolutePos(HUB), true);
        helper.assertValueEqual(dropped(helper, Items.RAW_IRON), 0, "raw iron out of a broken Hub");
        helper.assertValueEqual(dropped(helper, ForgeweaveItems.CASTER_HUB.get()), 1, "Hubs dropped");
        helper.assertValueEqual(rawIronInside(casters), 40, "raw iron the Casters still have");

        CasterHubBlockEntity hub = placeHub(helper, HUB, Direction.SOUTH);
        SearedCasterGameTests.core(helper).updateStructure();
        helper.getLevel().destroyBlock(helper.absolutePos(CASTER), true);
        helper.assertValueEqual(dropped(helper, Items.RAW_IRON), 20, "raw iron out of the broken Caster");
        helper.assertValueEqual(hub.casters(), List.of(casters[1]), "Casters the Hub still sees");
        helper.assertValueEqual(rawIronInside(casters[1]), 20, "raw iron in the other one");
        helper.succeed();
    }

    /** A pipe can hold on to a slot number from before a Caster was gone. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void slotsOfAGoneCasterAreEmpty(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        IItemHandler front = items(helper, HUB, Direction.SOUTH);
        casters[1].output().add(new ItemStack(Items.IRON_INGOT), 5);
        int slot = INPUTS + CasterOutput.SLOTS;
        helper.assertValueEqual(front.getSlots(), INPUTS + 2 * CasterOutput.SLOTS, "slots with two Casters");
        helper.assertValueEqual(front.getStackInSlot(slot).getCount(), 5, "ingots in the second Caster's first slot");
        helper.assertValueEqual(front.extractItem(slot, 2, true).getCount(), 2, "ingots promised");
        helper.assertValueEqual(ingots(casters), 5, "a promise takes nothing");
        helper.getLevel().destroyBlock(helper.absolutePos(SECOND), true);
        helper.assertValueEqual(front.getSlots(), INPUTS + CasterOutput.SLOTS, "slots with one Caster");
        helper.assertTrue(front.getStackInSlot(slot).isEmpty() && front.extractItem(slot, 64, false).isEmpty(), "nothing is left there");
        helper.assertValueEqual(dropped(helper, Items.IRON_INGOT), 5, "the ingots lie on the ground instead");
        helper.assertTrue(front.extractItem(-1, 64, false).isEmpty() && front.extractItem(999, 64, false).isEmpty(), "no such slots");
        helper.succeed();
    }

    /** What a chunk does: both are saved and loaded in the middle of a batch. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aReloadMidBatchLosesNothing(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        hub(helper).setFillsFirst(true);
        hub(helper).sides().setMode(BlockSides.Face.LEFT, SideMode.OFF);
        give(helper, new ItemStack(Items.RAW_IRON, 20));
        steps(casters[0], 5);
        casters[0] = reload(helper, CASTER);
        casters[1] = reload(helper, SECOND);
        CasterHubBlockEntity hub = reload(helper, HUB);
        helper.assertTrue(hub.fillsFirst() && hub.sides().mode(BlockSides.Face.LEFT) == SideMode.OFF, "the settings stay");
        SearedCasterGameTests.core(helper).updateStructure();
        helper.assertValueEqual(hub.casters(), List.of(casters), "Casters after the reload");
        helper.assertValueEqual(rawIronInside(casters), 20, "raw iron after the reload");
        run(casters);
        int out = takeAll(helper, HUB, Items.IRON_INGOT);
        helper.assertValueEqual(out * INGOT + iron(casters[0]) + iron(casters[1]), 20 * RAW_IRON_STANDARD, "mB of iron in the end");
        helper.assertValueEqual(out, 30, "ingots in the end");
        helper.succeed();
    }

    /** Without its core there is no way to a Caster, and what is inside waits. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aBrokenWallLeavesTheHubWithNobody(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        give(helper, new ItemStack(Items.RAW_IRON, 20));
        steps(casters[0], 5);
        helper.setBlock(LOOSE_BRICK, Blocks.AIR);
        SearedCasterGameTests.core(helper).updateStructure();
        helper.assertValueEqual(hub(helper).casters(), List.of(), "Casters without a multiblock");
        helper.assertValueEqual(give(helper, new ItemStack(Items.RAW_IRON, 4)).getCount(), 4, "raw iron nobody took");
        helper.assertValueEqual(rawIronInside(casters), 20, "raw iron inside meanwhile");
        helper.setBlock(LOOSE_BRICK, ForgeweaveBlocks.SEARED_BRICKS.get());
        SearedCasterGameTests.core(helper).updateStructure();
        run(casters);
        helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 30, "ingots after the repair");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aFullOutputLosesNothing(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        for (SearedCasterBlockEntity caster : casters) {
            caster.output().add(new ItemStack(Items.IRON_INGOT), CasterOutput.SLOTS * 64);
        }
        give(helper, new ItemStack(Items.RAW_IRON, 20));
        run(casters);
        helper.assertValueEqual(ingots(casters), 2 * CasterOutput.SLOTS * 64, "ingots while the output is full");
        int out = 0;
        for (int time = 0; time < 5; time++) {
            out += takeAll(helper, HUB, Items.IRON_INGOT);
            run(casters);
        }
        helper.assertValueEqual(out, 2 * CasterOutput.SLOTS * 64 + 30, "ingots once somebody takes them");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theToggleOffClosesTheInputButNotTheOutput(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        give(helper, new ItemStack(Items.RAW_IRON, 2));
        run(casters);
        give(helper, new ItemStack(Items.RAW_IRON, 20));
        steps(casters[0], 5);
        steps(casters[1], 5);
        try {
            ForgeweaveConfig.SEARED_CASTER.set(false);
            CasterHubBlockEntity hub = hub(helper);
            hub.workTick();
            steps(casters[0], 5);
            steps(casters[1], 5);
            assertStatus(helper, hub.view(helper.makeMockPlayer(GameType.SURVIVAL)), "disabled");
            helper.assertValueEqual(give(helper, new ItemStack(Items.RAW_IRON, 4)).getCount(), 4, "raw iron nobody took");
            helper.assertFalse(hub.accept(List.of(new ItemStack(Items.RAW_IRON)), AlloyCasterGameTests.ingotCast(), null, false), "nor an order");
            helper.assertValueEqual(rawIronInside(casters), 20, "raw iron given back to the inputs");
            helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 3, "ingots that were ready");
        } finally {
            ForgeweaveConfig.SEARED_CASTER.set(true);
        }
        run(casters);
        helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 30, "ingots once it is on again");
        helper.succeed();
    }

    /** Two Hubs on one smeltery look at the same slots, so neither can hand out what the other has. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void twoHubsShareTheSameCasters(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        placeHub(helper, LOOSE_BRICK, Direction.EAST);
        SearedCasterGameTests.core(helper).updateStructure();
        IItemHandler other = items(helper, LOOSE_BRICK, Direction.EAST);
        give(helper, new ItemStack(Items.RAW_IRON, 10));
        helper.assertTrue(other.insertItem(0, new ItemStack(Items.RAW_IRON, 10), false).isEmpty(), "the second Hub takes items too");
        helper.assertValueEqual(rawIronInside(casters), 20, "raw iron from both");
        run(casters);
        helper.assertValueEqual(other.extractItem(INPUTS, 4, false).getCount(), 4, "ingots out of the second Hub");
        helper.assertValueEqual(takeAll(helper, HUB, Items.IRON_INGOT), 26, "ingots left for the first");
        helper.assertValueEqual(takeAll(helper, LOOSE_BRICK, Items.IRON_INGOT), 0, "ingots left after that");
        helper.succeed();
    }

    // ------------------------------------------------------------------ sides

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theFrontStartsAsInAndOut(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        int outputs = 2 * CasterOutput.SLOTS;
        helper.assertValueEqual(items(helper, HUB, Direction.SOUTH).getSlots(), INPUTS + outputs, "slots of the front");
        helper.assertValueEqual(items(helper, HUB, Direction.UP).getSlots(), INPUTS, "slots of the top");
        helper.assertValueEqual(items(helper, HUB, Direction.DOWN).getSlots(), outputs, "slots of the bottom");
        helper.assertTrue(items(helper, HUB, Direction.NORTH) == null, "nothing through the back");
        helper.assertFalse(items(helper, HUB, Direction.DOWN).isItemValid(0, new ItemStack(Items.RAW_IRON)), "nothing goes in below");

        hub(helper).sides().setMode(BlockSides.Face.FRONT, SideMode.OFF);
        helper.assertTrue(items(helper, HUB, Direction.SOUTH) == null, "a face that is off");
        IItemHandler noSide = items(helper, HUB, null);
        helper.assertValueEqual(noSide.getSlots(), INPUTS + outputs, "slots for a caller without a side");
        helper.assertTrue(noSide.insertItem(0, new ItemStack(Items.RAW_IRON, 2), false).isEmpty(), "which can put items in");
        run(casters);
        helper.assertValueEqual(noSide.extractItem(INPUTS, 64, false).getCount(), 3, "and take the results");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void onePipeEmptiesEveryCastersLeftovers(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        for (SearedCasterBlockEntity caster : casters) {
            caster.leftovers().fill(new FluidStack(ForgeweaveFluids.IRON.still().get(), 100), IFluidHandler.FluidAction.EXECUTE);
        }
        casters[1].leftovers().fill(new FluidStack(ForgeweaveFluids.GOLD.still().get(), 50), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(fluids(helper, Direction.UP) == null, "an Input face gives no fluid");
        IFluidHandler pipe = fluids(helper, Direction.DOWN);
        FluidStack iron = new FluidStack(ForgeweaveFluids.IRON.still().get(), 1000);
        helper.assertValueEqual(pipe.drain(iron, IFluidHandler.FluidAction.SIMULATE).getAmount(), 200, "mB of iron promised");
        helper.assertValueEqual(pipe.drain(iron, IFluidHandler.FluidAction.EXECUTE).getAmount(), 200, "mB of iron drained");
        FluidStack rest = pipe.drain(1000, IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(rest.is(ForgeweaveFluids.GOLD.still().get()) && rest.getAmount() == 50, "then the gold, got " + rest);
        helper.assertTrue(pipe.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "and nothing after that");
        helper.assertValueEqual(pipe.fill(iron, IFluidHandler.FluidAction.EXECUTE), 0, "mB it lets in");
        helper.succeed();
    }

    // ------------------------------------------------------------------ pipes and hoppers

    /** A pipe tries a move by making it and taking it back, so an aborted one must leave no trace in any Caster. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAbortedTransactionThroughAHubLeavesEveryCasterAsItWas(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(BEFORE_HUB.getCenter()));
        Mixed rig = mixed(helper);
        Fluid iron = ForgeweaveFluids.IRON.still().get();
        rig.seared.input().insertAll(List.of(new ItemStack(Items.RAW_IRON, 10)), CastTarget.DEFAULT, false);
        rig.alloy.input().insertAll(List.of(AlloyCasterGameTests.ardite(5)), CastTarget.DEFAULT, false);
        rig.seared.output().setItem(0, new ItemStack(Items.IRON_INGOT, 20));
        rig.alloy.output().setItem(3, ForgeweaveItems.INGOT_MANYULLYN.toStack(10));
        for (CasterBlockEntity caster : List.of(rig.seared, rig.alloy)) {
            caster.leftovers().fill(new FluidStack(iron, 100), IFluidHandler.FluidAction.EXECUTE);
        }
        List<BlockPos> blocks = List.of(HUB, CASTER, SECOND);
        BlockPos at = helper.absolutePos(HUB);
        helper.getLevel().getBlockTicks().clearArea(BoundingBox.fromCorners(at, helper.absolutePos(SECOND)));
        List<CompoundTag> before = saved(helper, blocks);
        ResourceHandler<ItemResource> items = helper.getLevel().getCapability(Capabilities.Item.BLOCK, at, null);
        ResourceHandler<FluidResource> fluids = helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, at, null);
        ItemResource rawIron = ItemResource.of(Items.RAW_IRON);
        ItemResource cobalt = ItemResource.of(ForgeweaveItems.INGOT_COBALT.get());
        int manyullyn = INPUTS + CasterOutput.SLOTS + 3;
        try (Transaction outer = Transaction.openRoot()) {
            helper.assertValueEqual(items.insert(rawIron, 90, outer), 90, "raw iron taken in the transaction");
            helper.assertValueEqual(items.extract(INPUTS, ItemResource.of(Items.IRON_INGOT), 5, outer), 5, "iron ingots given");
            helper.assertValueEqual(fluids.extract(FluidResource.of(iron), 150, outer), 150, "mB out of both Casters");
            try (Transaction inner = Transaction.open(outer)) {
                helper.assertValueEqual(items.insert(cobalt, 3, inner), 3, "cobalt taken");
                helper.assertValueEqual(count(rig.alloy.input(), ForgeweaveItems.INGOT_COBALT.get()), 3, "cobalt beside the ardite");
                helper.assertValueEqual(items.extract(manyullyn, ItemResource.of(ForgeweaveItems.INGOT_MANYULLYN.get()), 64, inner), 10,
                        "manyullyn given");
                helper.assertValueEqual(fluids.extract(FluidResource.of(iron), 1000, inner), 50, "mB left to drain");
            }
            helper.assertTrue(count(rig.alloy.input(), ForgeweaveItems.INGOT_COBALT.get()) == 0
                    && count(rig.alloy.output(), ForgeweaveItems.INGOT_MANYULLYN.get()) == 10, "the inner abort undoes only the inner part");
            helper.assertValueEqual(rawIronInside(rig.seared), 100, "raw iron after the inner abort");
            helper.assertValueEqual(leftovers(rig), 50, "mB after the inner abort");
        }
        helper.assertValueEqual(saved(helper, blocks), before, "contents after the abort");
        for (BlockPos pos : blocks) {
            helper.assertFalse(isScheduled(helper, pos, helper.getBlockState(pos).getBlock()), "an aborted transaction wakes " + pos);
        }
        helper.assertFalse(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "nothing has gone in yet");

        try (Transaction transaction = Transaction.openRoot()) {
            items.insert(rawIron, 90, transaction);
            items.extract(manyullyn, ItemResource.of(ForgeweaveItems.INGOT_MANYULLYN.get()), 4, transaction);
            fluids.extract(FluidResource.of(iron), 150, transaction);
            transaction.commit();
        }
        helper.assertValueEqual(rawIronInside(rig.seared), 100, "raw iron after the commit");
        helper.assertValueEqual(count(rig.alloy.output(), ForgeweaveItems.INGOT_MANYULLYN.get()), 6, "manyullyn after the commit");
        helper.assertValueEqual(leftovers(rig), 50, "mB after the commit");
        for (BlockPos pos : blocks) {
            helper.assertTrue(isScheduled(helper, pos, helper.getBlockState(pos).getBlock()), "a committed one doesn't wake " + pos);
        }
        helper.assertTrue(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "an item that went in must grant it");
        helper.succeed();
    }

    /** Vanilla's own hoppers go through the item capability too. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void hoppersFeedAndEmptyTheCastersThroughAHubWithoutLosingAnything(GameTestHelper helper) {
        Mixed rig = mixed(helper);
        hub(helper).sides().setPushes(false);
        rig.seared.sides().setPushes(false);
        rig.alloy.sides().setPushes(false);
        helper.setBlock(HUB.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity above = helper.getBlockEntity(HUB.above(), HopperBlockEntity.class);
        above.setItem(0, new ItemStack(Items.RAW_IRON, 2));
        above.setItem(1, AlloyCasterGameTests.ardite(2));
        rig.alloy.input().insertAll(List.of(AlloyCasterGameTests.cobalt(2)), CastTarget.DEFAULT, false); // so the ardite belongs there
        helper.setBlock(HUB.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.SOUTH));
        HopperBlockEntity below = helper.getBlockEntity(HUB.below(), HopperBlockEntity.class);
        helper.succeedWhen(() -> {
            helper.assertTrue(above.isEmpty(), "everything has gone in");
            run(rig.seared, rig.alloy); // melting takes longer than the test, so don't wait for their own ticks
            helper.assertValueEqual(below.countItem(Items.IRON_INGOT), 3, "iron ingots in the hopper below");
            helper.assertValueEqual(below.countItem(ForgeweaveItems.INGOT_MANYULLYN.get()), 2, "manyullyn in the hopper below");
            for (CasterBlockEntity caster : List.of(rig.seared, rig.alloy)) {
                helper.assertTrue(caster.input().isEmpty() && caster.output().isEmpty() && caster.batch() == null
                        && caster.leftovers().fluids().isEmpty(), "nothing left inside " + caster);
            }
        });
    }

    // ------------------------------------------------------------------ on its own

    /** From a hopper on top to a chest in front, on nothing but the blocks' own scheduled ticks. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void itFillsTheChestInFrontAndGoesBackToSleep(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        helper.setBlock(BEFORE_HUB, Blocks.CHEST);
        give(helper, new ItemStack(Items.RAW_IRON, 2));
        give(helper, new ItemStack(Items.RAW_IRON, 2));
        helper.assertTrue(rawIronInside(casters[0]) == 2 && rawIronInside(casters[1]) == 2, "each Caster has some");
        boolean[] lit = new boolean[1];
        helper.onEachTick(() -> lit[0] |= helper.getBlockState(HUB).getValue(CasterPartBlock.WORKING));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(count(helper.getBlockEntity(BEFORE_HUB, ChestBlockEntity.class), Items.IRON_INGOT), 6, "ingots in the chest");
            helper.assertValueEqual(ingots(casters), 0, "ingots left behind");
            helper.assertTrue(lit[0], "its front lit up while they worked");
            helper.assertFalse(helper.getBlockState(HUB).getValue(CasterPartBlock.WORKING), "and went dark after");
            helper.assertFalse(isScheduled(helper, HUB, ForgeweaveBlocks.CASTER_HUB.get()), "the Hub is asleep");
            helper.assertFalse(isScheduled(helper, CASTER, ForgeweaveBlocks.SEARED_CASTER.get()), "and so are the Casters");
        });
    }

    /** With Casters at work and nowhere to push to, nothing keeps it awake. */
    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void anIdleHubTakesNoTicks(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        casters[0].output().add(new ItemStack(Items.IRON_INGOT), 5);
        helper.runAfterDelay(60, () -> {
            helper.assertFalse(isScheduled(helper, HUB, ForgeweaveBlocks.CASTER_HUB.get()), "no tick is due without a chest");
            helper.setBlock(BEFORE_HUB, Blocks.CHEST);
        });
        helper.runAfterDelay(130, () -> {
            helper.assertValueEqual(count(helper.getBlockEntity(BEFORE_HUB, ChestBlockEntity.class), Items.IRON_INGOT), 5, "ingots, now that there is one");
            helper.assertFalse(isScheduled(helper, HUB, ForgeweaveBlocks.CASTER_HUB.get()), "no tick is due after that");
            helper.succeed();
        });
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void pullFetchesOnlyWhatACasterCanUse(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        CasterHubBlockEntity hub = hub(helper);
        helper.setBlock(HUB.above(), Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(HUB.above(), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.STICK, 7));
        chest.setItem(1, new ItemStack(Items.RAW_IRON, 30));
        hub.workTick();
        helper.assertValueEqual(rawIronInside(casters), 0, "raw iron with Pull off, as it starts");
        hub.sides().setPulls(true);
        hub.workTick();
        helper.assertValueEqual(rawIronInside(casters), 30, "raw iron pulled");
        helper.assertTrue(count(chest, Items.RAW_IRON) == 0 && count(chest, Items.STICK) == 7, "the sticks stay");
        helper.succeed();
    }

    // ------------------------------------------------------------------ the screen's side

    @GameTest(template = "smeltery", timeoutTicks = 100)
    @SuppressWarnings("removal")
    public static void theListOpensACasterInReach(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(BEFORE_HUB.getCenter()));
        SearedCasterBlockEntity[] casters = twoSeared(helper);
        casters[1].rack().setItem(1, ForgeweaveItems.CAST_NUGGET.toStack());
        CasterHubBlockEntity hub = hub(helper);
        player.openMenu(hub);
        helper.assertTrue(player.containerMenu instanceof CasterHubMenu, "the Hub's own screen");
        CasterHubMenu menu = (CasterHubMenu) player.containerMenu;
        menu.broadcastChanges();
        CasterHubView view = menu.view();
        helper.assertValueEqual(view.rows().stream().map(CasterHubView.Row::pos).toList(),
                List.of(helper.absolutePos(CASTER), helper.absolutePos(SECOND)), "rows");
        helper.assertTrue(view.rows().stream().allMatch(row -> row.inReach() && row.shown().is(ForgeweaveItems.CAST_INGOT.get())),
                "both in reach, both on their ingot cast");
        helper.assertValueEqual(view.casts().stream().map(ItemStack::getItem).toList(), List.of(ForgeweaveItems.CAST_INGOT.get(),
                ForgeweaveItems.CAST_NUGGET.get(), ForgeweaveBlocks.CASTING_BASIN.get().asItem()), "every cast once");

        helper.assertTrue(menu.clickMenuButton(player, CasterHubMenu.FILL_FIRST_BUTTON) && hub.fillsFirst(), "the mode button");
        menu.clickMenuButton(player, CasterHubMenu.EVENLY_BUTTON);
        helper.assertFalse(hub.fillsFirst(), "and back");
        menu.clickMenuButton(player, CasterHubMenu.SIDES_BUTTON + BlockSides.PULL_BUTTON);
        helper.assertTrue(hub.sides().pulls(), "the side settings");
        for (int id : new int[] {-1, Integer.MIN_VALUE, CasterHubMenu.OPEN_BUTTON + 2, Integer.MAX_VALUE}) {
            menu.clickMenuButton(player, id);
            helper.assertTrue(player.containerMenu == menu, "a made-up button opens nothing: " + id);
        }

        player.snapTo(helper.absoluteVec(BEFORE_HUB.getCenter()).add(0, 0, 30));
        menu.clickMenuButton(player, CasterHubMenu.OPEN_BUTTON + 1);
        helper.assertTrue(player.containerMenu == menu && !menu.stillValid(player), "nothing opens from too far away");
        player.snapTo(helper.absoluteVec(BEFORE_HUB.getCenter()));
        menu.clickMenuButton(player, CasterHubMenu.OPEN_BUTTON + 1);
        helper.assertTrue(player.containerMenu instanceof SearedCasterMenu, "the Caster's own screen");
        player.closeContainer();
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    @SuppressWarnings("removal")
    public static void anItemHandedOverGrantsOneDoor(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(BEFORE_HUB.getCenter()));
        twoSeared(helper);
        IItemHandler top = items(helper, HUB, Direction.UP);
        top.insertItem(0, new ItemStack(Items.RAW_IRON), true);
        top.insertItem(0, new ItemStack(Items.STICK), false);
        helper.assertFalse(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "nothing has gone in yet");
        top.insertItem(0, new ItemStack(Items.RAW_IRON), false);
        helper.assertTrue(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "an item that went in must grant it");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    @SuppressWarnings("removal")
    public static void aPatternGrantsOneDoorToo(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(helper.absoluteVec(BEFORE_HUB.getCenter()));
        twoSeared(helper);
        IngredientOrder order = new IngredientOrder(List.of(new ItemStack(Items.RAW_IRON, 2)));
        order.placeIn(hub(helper), true);
        helper.assertFalse(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "only asked so far");
        order.placeIn(hub(helper), false);
        helper.assertTrue(AdvancementGameTests.isGranted(helper, player, "smeltery/caster_hub"), "an order that went in must grant it");
        helper.succeed();
    }

    // ------------------------------------------------------------------ rigs

    private record Mixed(SearedCasterBlockEntity seared, AlloyCasterBlockEntity alloy) {}

    /** A lit 3x3x1 smeltery with a Hub and two seared Casters in a row, each with an ingot cast. */
    private static SearedCasterBlockEntity[] twoSeared(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 1);
        SearedCasterBlockEntity[] both = {SearedCasterGameTests.placeCaster(helper, CASTER, Direction.SOUTH),
                SearedCasterGameTests.placeCaster(helper, SECOND, Direction.SOUTH)};
        placeHub(helper, HUB, Direction.SOUTH);
        lightUp(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        return both;
    }

    /** The same with an Alloy Caster for manyullyn in the second place. */
    private static Mixed mixed(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 1);
        Mixed rig = new Mixed(SearedCasterGameTests.placeCaster(helper, CASTER, Direction.SOUTH),
                AlloyCasterGameTests.placeCaster(helper, SECOND, Direction.SOUTH));
        placeHub(helper, HUB, Direction.SOUTH);
        lightUp(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        return rig;
    }

    private static CasterHubBlockEntity placeHub(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos, ForgeweaveBlocks.CASTER_HUB.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, facing));
        return helper.getBlockEntity(pos, CasterHubBlockEntity.class);
    }

    private static CasterHubBlockEntity hub(GameTestHelper helper) {
        return helper.getBlockEntity(HUB, CasterHubBlockEntity.class);
    }

    /** Puts {@code stack} in through the top, like a hopper. Returns what is left of it. */
    private static ItemStack give(GameTestHelper helper, ItemStack stack) {
        return items(helper, HUB, Direction.UP).insertItem(0, stack, false);
    }

    /** Takes every {@code item} out through the Hub at {@code pos}, like a pipe. */
    private static int takeAll(GameTestHelper helper, BlockPos pos, Item item) {
        IItemHandler handler = items(helper, pos, null);
        int taken = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (handler.getStackInSlot(slot).is(item)) {
                taken += handler.extractItem(slot, 64, false).getCount();
            }
        }
        return taken;
    }

    private static IFluidHandler fluids(GameTestHelper helper, Direction side) {
        return TransferBridge.fluidAt(helper.getLevel(), helper.absolutePos(HUB), side);
    }

    private static int leftovers(Mixed rig) {
        return rig.seared.leftovers().getFluidAmount() + rig.alloy.leftovers().getFluidAmount();
    }

    private static List<CompoundTag> saved(GameTestHelper helper, List<BlockPos> blocks) {
        return blocks.stream().map(pos -> helper.getLevel().getBlockEntity(helper.absolutePos(pos))
                .saveWithoutMetadata(helper.getLevel().registryAccess())).toList();
    }

    private static boolean isScheduled(GameTestHelper helper, BlockPos pos, Block block) {
        return helper.getLevel().getBlockTicks().hasScheduledTick(helper.absolutePos(pos), block);
    }

    private static void assertStatus(GameTestHelper helper, CasterHubView view, String key) {
        String actual = view.status().text().getContents() instanceof TranslatableContents contents ? contents.getKey() : "<none>";
        helper.assertTrue(actual.endsWith(".status." + key), "expected the status " + key + ", got " + actual);
    }
}
