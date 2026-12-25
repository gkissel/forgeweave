package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.IngredientOrder;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.compat.rs2.AutocrafterItems;
import dev.gkissel.forgeweave.compat.rs2.PatternInputs;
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

    // ------------------------------------------------------------------ the way an Autocrafter puts them in

    /** Everybody else keeps the inventory. Reinforced deepslate stands in for the Autocrafter here. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void anAutocrafterFindsADoorForOrders(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        caster.rack().setDefault(1);
        Direction side = Direction.UP;
        ResourceHandler<ItemResource> inventory = itemsAt(helper, side);
        helper.setBlock(CASTER.relative(side), Blocks.REINFORCED_DEEPSLATE);
        ResourceHandler<ItemResource> door = itemsAt(helper, side);
        helper.assertTrue(door instanceof AutocrafterItems && !(inventory instanceof AutocrafterItems), "a door only for an Autocrafter");
        helper.assertFalse(itemsAt(helper, Direction.DOWN) instanceof AutocrafterItems, "the other sides stay as they are");
        helper.assertTrue(door.getResource(0).isEmpty(), "nothing to do yet");
        helper.assertValueEqual(put(door, true, new ItemStack(Items.RAW_IRON, 2)), 2, "raw iron taken");
        helper.assertFalse(door.getResource(0).isEmpty(), "it has something to do");
        try {
            ForgeweaveConfig.REFINED_STORAGE_AUTOCRAFTING.set(false);
            helper.assertValueEqual(put(door, true, new ItemStack(Items.RAW_IRON, 2)), 2, "raw iron for the default cast, with the toggle off");
            helper.assertValueEqual(door.size(), inventory.size(), "slots with the toggle off");
        } finally {
            ForgeweaveConfig.REFINED_STORAGE_AUTOCRAFTING.set(true);
        }
        run(caster);
        helper.assertValueEqual(count(caster.output(), Items.IRON_INGOT), 3, "ingots, from the order");
        helper.assertValueEqual(caster.leftovers().getFluidAmount(), 3 * 144, "mB that aren't enough for a gear, the default");

        caster.sides().setMode(BlockSides.Face.TOP, SideMode.OUTPUT);
        helper.assertValueEqual(put(itemsAt(helper, side), true, new ItemStack(Items.RAW_IRON, 2)), 0, "raw iron on a side that takes no items");
        helper.setBlock(CASTER.relative(side), Blocks.AIR);
        helper.assertFalse(itemsAt(helper, side) instanceof AutocrafterItems, "the inventory is back without the Autocrafter");
        helper.succeed();
    }

    /** Cobalt alone is nothing for this Caster, but the pattern says that ardite is coming. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void kindsThatComeOneByOneAreOneOrder(GameTestHelper helper) {
        AlloyCasterBlockEntity caster = AlloyCasterGameTests.smeltery(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        ItemStack cobalt = ForgeweaveItems.RAW_COBALT.toStack(2);
        ItemStack ardite = ForgeweaveItems.RAW_ARDITE.toStack(2);
        ResourceHandler<ItemResource> door = door(caster, inputs(true, cobalt, ardite));
        BlockPos at = helper.absolutePos(CASTER);
        helper.getLevel().getBlockTicks().clearArea(new BoundingBox(at));
        CompoundTag before = caster.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertValueEqual(put(door, false, cobalt, ardite), 4, "raw metal it would take");
        helper.assertValueEqual(caster.saveWithoutMetadata(helper.getLevel().registryAccess()), before, "contents after the abort");
        helper.assertFalse(helper.getLevel().getBlockTicks().hasScheduledTick(at, ForgeweaveBlocks.ALLOY_CASTER.get()), "an aborted order wakes it");
        helper.assertValueEqual(put(door, true, ardite, cobalt), 4, "raw metal taken, in the other order");
        helper.assertTrue(helper.getLevel().getBlockTicks().hasScheduledTick(at, ForgeweaveBlocks.ALLOY_CASTER.get()), "an order doesn't wake it");
        helper.assertValueEqual(inside(caster), 4, "raw metal inside");
        run(caster);
        helper.assertValueEqual(count(caster.output(), ForgeweaveItems.INGOT_MANYULLYN.get()), 3, "manyullyn ingots");
        helper.succeed();
    }

    /** The Autocrafter loses what is refused after a first yes, so the last kind has to be refused while it is still asking. */
    @GameTest(template = "smeltery", timeoutTicks = 100)
    public static void aPatternThatMakesNothingIsRefusedInTime(GameTestHelper helper) {
        SearedCasterBlockEntity caster = racked(helper);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        ItemStack stick = new ItemStack(Items.STICK);
        helper.assertValueEqual(put(door(caster, inputs(true, iron, stick)), true, iron, stick), 0, "items taken for iron and a stick");
        helper.assertValueEqual(put(door(caster, inputs(true, iron, stick)), true, stick, iron), 0, "items taken for a stick and iron");
        helper.assertValueEqual(put(door(caster, inputs(true, stick)), true, stick), 0, "sticks taken, with nothing else to come");
        helper.assertValueEqual(put(door(caster), true, stick), 0, "sticks taken for a pattern nobody knows");
        helper.assertValueEqual(put(door(caster, inputs(false, iron)), true, iron), 0, "iron taken for a pattern with a fluid in it");
        helper.assertValueEqual(put(door(caster, inputs(true, iron)), true, new ItemStack(Items.IRON_INGOT, 3)), 3, "iron taken for a pattern nobody knows");
        PatternInputs eitherOne = new PatternInputs(List.of(new PatternInputs.Slot(3,
                Set.of(ItemResource.of(Items.STICK), ItemResource.of(Items.IRON_INGOT)))), true);
        helper.assertValueEqual(put(door(caster, eitherOne), true, stick, iron), 0, "items taken for a slot filled with both of its choices");

        helper.setBlock(CASTER.south(), Blocks.REDSTONE_BLOCK);
        helper.assertValueEqual(put(door(caster, inputs(true, iron)), true, iron), 0, "iron taken under a redstone signal");
        helper.assertValueEqual(inside(caster), 3, "items inside");
        helper.assertTrue(helper.getEntities(EntityType.ITEM).isEmpty(), "nothing lands on the ground");
        helper.succeed();
    }

    private static ResourceHandler<ItemResource> itemsAt(GameTestHelper helper, Direction side) {
        return helper.getLevel().getCapability(Capabilities.Item.BLOCK, helper.absolutePos(CASTER), side);
    }

    /** What an Autocrafter on top with {@code patterns} in it finds. */
    private static ResourceHandler<ItemResource> door(CasterBlockEntity caster, PatternInputs... patterns) {
        return new AutocrafterItems(caster, Direction.UP, () -> null, () -> List.of(patterns));
    }

    private static PatternInputs inputs(boolean itemsOnly, ItemStack... items) {
        return new PatternInputs(Stream.of(items).map(item -> new PatternInputs.Slot(item.getCount(), Set.of(ItemResource.of(item)))).toList(), itemsOnly);
    }

    /** The way an Autocrafter does it: kind after kind, all or nothing. Returns how many items were taken. */
    private static int put(ResourceHandler<ItemResource> door, boolean commit, ItemStack... items) {
        int taken = 0;
        try (Transaction transaction = Transaction.openRoot()) {
            for (ItemStack item : items) {
                int fits = door.insert(ItemResource.of(item), item.getCount(), transaction);
                if (fits < item.getCount()) {
                    return 0;
                }
                taken += fits;
            }
            if (commit) {
                transaction.commit();
            }
        }
        return taken;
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
        helper.assertTrue(order.placeIn(caster, true), "expected the Caster to say yes to " + order);
        helper.assertValueEqual(inside(caster), before, "items inside after only asking");
        helper.assertTrue(order.placeIn(caster, false), "expected the Caster to take " + order);
        int ordered = List.of(items).stream().mapToInt(ItemStack::getCount).sum();
        helper.assertValueEqual(inside(caster), before + ordered, "items inside after " + order);
    }

    private static void assertRefused(GameTestHelper helper, CasterBlockEntity caster, String why, ItemStack... items) {
        IngredientOrder order = new IngredientOrder(List.of(items));
        int before = inside(caster);
        helper.assertFalse(order.placeIn(caster, true), "says no: " + why);
        helper.assertFalse(order.placeIn(caster, false), "refused: " + why);
        helper.assertValueEqual(inside(caster), before, "items inside after " + why);
    }
}
