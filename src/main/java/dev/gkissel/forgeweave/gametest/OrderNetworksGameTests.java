package dev.gkissel.forgeweave.gametest;

import static dev.gkissel.forgeweave.gametest.CasterHubGameTests.HUB;
import static dev.gkissel.forgeweave.gametest.CasterHubGameTests.hub;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.CASTER;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.SECOND;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.clear;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.count;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.items;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.reload;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.run;
import static dev.gkissel.forgeweave.gametest.SearedCasterGameTests.steps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.OrderNetworks;
import dev.gkissel.forgeweave.caster.PatternOrder;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Several networks that order from one Caster Hub at the same time, each of which has to get its own results
 * and nobody else's. AE2, Refined Storage 2 and Super Cool Calculator have done it on a real server, see the
 * PR. Here two networks are made of wool: a block belongs to one if the wool is there or on top of it.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class OrderNetworksGameTests {
    private static final String RED = "test_red";
    private static final String BLUE = "test_blue";

    static {
        register(RED, Blocks.WOOL.red());
        register(BLUE, Blocks.WOOL.blue());
    }

    private static void register(String network, Block wool) {
        OrderNetworks.register(network, (level, pos, side) -> level.getBlockState(pos).is(wool) || level.getBlockState(pos.above()).is(wool));
    }

    /** Push goes through the faces in turn, front first, so the first network would get everything. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void pushSortsTheResultsByWhoOrderedThem(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = CasterHubGameTests.twoSeared(helper);
        twoNetworks(helper);
        place(helper, ingots(), RED, 1);
        place(helper, ingots(), BLUE, 3);
        helper.setBlock(HUB.south(), Blocks.CHEST);
        helper.setBlock(HUB.south().above(), Blocks.WOOL.red());
        helper.setBlock(HUB.above(), Blocks.CHEST);
        helper.setBlock(HUB.above(2), Blocks.WOOL.blue());
        run(casters);
        hub(helper).workTick();
        helper.assertValueEqual(count(helper.getBlockEntity(HUB.south(), ChestBlockEntity.class), Items.IRON_INGOT), 3, "ingots for red");
        helper.assertValueEqual(count(helper.getBlockEntity(HUB.above(), ChestBlockEntity.class), Items.IRON_INGOT), 9, "ingots for blue");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aNetworkSeesAndTakesOnlyItsOwn(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = CasterHubGameTests.twoSeared(helper);
        twoNetworks(helper);
        place(helper, ingots(), RED, 1);
        place(helper, ingots(), BLUE, 2);
        helper.assertTrue(TransferBridge.insert(items(helper, HUB, Direction.UP), 0, new ItemStack(Items.RAW_IRON, 2), false).isEmpty(), "a hopper's iron");
        run(casters);
        helper.assertValueEqual(inSight(helper, null, Items.IRON_INGOT), 12, "ingots in all");
        helper.assertValueEqual(inSight(helper, Direction.SOUTH, Items.IRON_INGOT), 6, "red sees its own 3 and the hopper's");
        helper.assertValueEqual(inSight(helper, Direction.UP, Items.IRON_INGOT), 9, "blue sees its own 6 and the hopper's");

        helper.assertValueEqual(take(helper, Direction.SOUTH, Items.IRON_INGOT, 64), 6, "taken by red");
        helper.assertValueEqual(take(helper, Direction.SOUTH, Items.IRON_INGOT, 64), 0, "nothing left for red");
        helper.assertValueEqual(take(helper, Direction.UP, Items.IRON_INGOT, 64), 6, "the rest is blue's");
        helper.assertValueEqual(inSight(helper, null, Items.IRON_INGOT), 0, "ingots left over");
        helper.succeed();
    }

    /** A chest or a player is nobody's network, and what they take is gone for whoever ordered it. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void whatAPlayerTakesIsNotOwedAnyMore(GameTestHelper helper) {
        SearedCasterBlockEntity[] casters = CasterHubGameTests.twoSeared(helper);
        twoNetworks(helper);
        place(helper, ingots(), BLUE, 2);
        run(casters);
        helper.assertValueEqual(take(helper, null, Items.IRON_INGOT, 64), 6, "taken without a side");
        TransferBridge.insert(items(helper, HUB, Direction.UP), 0, new ItemStack(Items.RAW_IRON, 2), false);
        run(casters);
        helper.assertValueEqual(inSight(helper, Direction.SOUTH, Items.IRON_INGOT), 3, "a hopper's ingots are anyone's");
        helper.succeed();
    }

    /** Items an alloy has no use for come back out, and belong to the order as well. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void theSurplusOfAnOrderGoesBackToItsNetwork(GameTestHelper helper) {
        AlloyCasterBlockEntity alloy = CasterHubGameTests.mixed(helper).alloy();
        twoNetworks(helper);
        PatternOrder tooMuch = order(new ItemStack(ForgeweaveItems.INGOT_MANYULLYN.get(), 2), AlloyCasterGameTests.cobalt(5),
                AlloyCasterGameTests.ardite(2));
        place(helper, tooMuch, BLUE, 1);
        run(alloy);
        Item cobalt = AlloyCasterGameTests.cobalt(1).getItem();
        helper.assertValueEqual(inSight(helper, null, cobalt), 3, "cobalt left over");
        helper.assertValueEqual(inSight(helper, Direction.SOUTH, cobalt), 0, "for red");
        helper.assertValueEqual(inSight(helper, Direction.UP, cobalt), 3, "for blue");
        helper.succeed();
    }

    /** Dozens of orders from both, for the same and for different things, with reloads whenever they hurt most. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void everyNetworkIsPaidInFull(GameTestHelper helper) {
        List<PatternOrder> orders = List.of(ingots(), order(new ItemStack(Items.IRON_NUGGET, 9), new ItemStack(Items.IRON_INGOT)), manyullyn());
        for (int seed = 0; seed < 5; seed++) {
            clear(helper);
            CasterHubGameTests.mixed(helper);
            twoNetworks(helper);
            RandomSource random = RandomSource.create(seed);
            Map<String, int[]> promised = new LinkedHashMap<>(Map.of(RED, new int[orders.size()], BLUE, new int[orders.size()]));
            Map<String, int[]> got = new LinkedHashMap<>(Map.of(RED, new int[orders.size()], BLUE, new int[orders.size()]));
            for (int step = 0; step < 2000 || step < 100_000 && !hub(helper).isDone(); step++) {
                if (step < 2000 && random.nextInt(25) == 0) {
                    int which = random.nextInt(orders.size());
                    String network = random.nextBoolean() ? RED : BLUE;
                    if (orders.get(which).placeIn(hub(helper), network, false)) {
                        promised.get(network)[which] += orders.get(which).outputs().getFirst().getCount();
                    }
                }
                SearedCasterGameTests.wallTank(helper).fill(new FluidStack(Fluids.LAVA, 1000), false);
                for (BlockPos pos : List.of(CASTER, SECOND)) {
                    if (random.nextInt(60) == 0) {
                        reload(helper, pos);
                    }
                    steps(helper.getBlockEntity(pos, CasterBlockEntity.class), 1);
                }
                for (String network : List.of(RED, BLUE)) {
                    if (random.nextInt(20) == 0) {
                        for (int which = 0; which < orders.size(); which++) {
                            got.get(network)[which] += take(helper, network.equals(RED) ? Direction.SOUTH : Direction.UP,
                                    orders.get(which).outputs().getFirst().getItem(), 1 + random.nextInt(40));
                        }
                    }
                }
            }
            for (String network : List.of(RED, BLUE)) {
                for (int which = 0; which < orders.size(); which++) {
                    helper.assertTrue(promised.get(network)[which] > 0, "seed " + seed + ": " + network + " ordered nothing, so this proves nothing");
                    helper.assertValueEqual(got.get(network)[which], promised.get(network)[which],
                            "seed " + seed + ": " + orders.get(which).outputs().getFirst().getItem() + " for " + network);
                }
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    /** Red in front of the Hub and blue on top of it. */
    private static void twoNetworks(GameTestHelper helper) {
        helper.setBlock(HUB.south(), Blocks.WOOL.red());
        helper.setBlock(HUB.above(), Blocks.WOOL.blue());
        hub(helper).sides().setMode(BlockSides.Face.TOP, SideMode.IN_AND_OUT);
    }

    /** Not constants: a stack needs its item's components, and those aren't there yet when this class is loaded. */
    private static PatternOrder ingots() {
        return order(new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.RAW_IRON, 2));
    }

    private static PatternOrder manyullyn() {
        return order(new ItemStack(ForgeweaveItems.INGOT_MANYULLYN.get(), 2), AlloyCasterGameTests.cobalt(2), AlloyCasterGameTests.ardite(2));
    }

    private static PatternOrder order(ItemStack result, ItemStack... inputs) {
        return new PatternOrder(List.of(inputs), List.of(result));
    }

    private static void place(GameTestHelper helper, PatternOrder order, String network, int times) {
        for (int time = 0; time < times; time++) {
            helper.assertTrue(order.placeIn(hub(helper), network, false), "an order for " + network);
        }
    }

    private static int inSight(GameTestHelper helper, Direction side, Item item) {
        ResourceHandler<ItemResource> face = items(helper, HUB, side);
        return IntStream.range(0, face.size()).mapToObj(slot -> TransferBridge.stackIn(face, slot)).filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /** Takes up to {@code most} out of each slot. Whatever it is offered it has to get. */
    private static int take(GameTestHelper helper, Direction side, Item item, int most) {
        ResourceHandler<ItemResource> face = items(helper, HUB, side);
        List<ItemStack> taken = new ArrayList<>();
        for (int slot = 0; slot < face.size(); slot++) {
            if (TransferBridge.stackIn(face, slot).is(item)) {
                int offered = TransferBridge.extract(face, slot, most, true).getCount();
                taken.add(TransferBridge.extract(face, slot, most, false));
                helper.assertValueEqual(taken.getLast().getCount(), offered, "what slot " + slot + " gives after it said so");
            }
        }
        return taken.stream().mapToInt(ItemStack::getCount).sum();
    }
}
