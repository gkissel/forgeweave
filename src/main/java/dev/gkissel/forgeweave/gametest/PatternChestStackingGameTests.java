package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;

import net.neoforged.neoforge.capabilities.Capabilities;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ChestBlockEntity;
import dev.gkissel.forgeweave.block.ChestKind;
import dev.gkissel.forgeweave.block.CraftingStationBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PartBuilderBlockEntity;
import dev.gkissel.forgeweave.block.StencilTableBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ChestMenu;
import dev.gkissel.forgeweave.menu.CraftingStationMenu;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.StencilTableMenu;

/**
 * Issue #1256: duplicate patterns and casts stack in the Pattern Chest. Every way in and out of the
 * chest is checked against the same rule: a duplicate fills the stacks already there before it opens
 * another slot, and the number of items never changes.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PatternChestStackingGameTests {
    private static final BlockPos POS = new BlockPos(1, 2, 1);
    private static final BlockPos CHEST = POS.east();
    private static final int FIRST_PLAYER_SLOT = ChestBlockEntity.MAX_SLOTS;

    private static ItemStack cast(int count) {
        return new ItemStack(ForgeweaveItems.CAST_PICKAXE_HEAD.get(), count);
    }

    private static ItemStack pattern(int count) {
        return new ItemStack(ForgeweaveItems.PATTERN_PICKAXE_HEAD.get(), count);
    }

    private static ItemStack renamed(ItemStack stack) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("x"));
        return stack;
    }

    private static ChestBlockEntity place(GameTestHelper helper, BlockPos pos, ItemStack... contents) {
        helper.setBlock(pos, ForgeweaveBlocks.PATTERN_CHEST.get());
        ChestBlockEntity chest = helper.getBlockEntity(pos, ChestBlockEntity.class);
        for (int i = 0; i < contents.length; i++) {
            chest.container().setItem(i, contents[i]);
        }
        return chest;
    }

    private static ChestMenu open(GameTestHelper helper, ChestBlockEntity chest, Player player) {
        return new ChestMenu(ChestKind.PATTERN, 0, player.getInventory(), chest.container(),
                ContainerLevelAccess.create(helper.getLevel(), chest.getBlockPos()));
    }

    private static ResourceHandler<ItemResource> handler(GameTestHelper helper, BlockPos pos) {
        return TransferBridge.itemsAt(helper.getLevel(), helper.absolutePos(pos), null);
    }

    /** Asserts the chest's slots from the first one on, plus the one free slot it always keeps. */
    private static void assertCounts(GameTestHelper helper, Container chest, int... counts) {
        for (int i = 0; i < counts.length; i++) {
            helper.assertValueEqual(chest.getItem(i).getCount(), counts[i], "count in slot " + i);
        }
        helper.assertValueEqual(chest.getContainerSize(), counts.length + 1, "capacity");
    }

    private static void drag(AbstractContainerMenu menu, Player player, int... slots) {
        menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, 0), ContainerInput.QUICK_CRAFT, player);
        for (int slot : slots) {
            menu.clicked(slot, AbstractContainerMenu.getQuickcraftMask(1, 0), ContainerInput.QUICK_CRAFT, player);
        }
        menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, 0), ContainerInput.QUICK_CRAFT, player);
    }

    // ------------------------------------------------------------------ the chest's own screen

    @GameTest(template = "empty")
    public static void clickingFillsTheStackThenOpensASecondSlot(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(60));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = open(helper, chest, player);
        menu.setCarried(cast(10));

        menu.clicked(1, 0, ContainerInput.PICKUP, player);
        assertCounts(helper, chest.container(), 60);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        assertCounts(helper, chest.container(), 64);
        helper.assertValueEqual(menu.getCarried().getCount(), 6, "casts left on the cursor");
        menu.clicked(1, 0, ContainerInput.PICKUP, player);
        assertCounts(helper, chest.container(), 64, 6);
        helper.assertTrue(menu.getCarried().isEmpty(), "expected the cursor to be empty");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void takingAStackOutAndPuttingItBackKeepsTheCount(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(40));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = open(helper, chest, player);

        menu.clicked(0, 1, ContainerInput.PICKUP, player); // half
        assertCounts(helper, chest.container(), 20);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        assertCounts(helper, chest.container(), 40);
        menu.clicked(0, 0, ContainerInput.PICKUP, player); // all of it
        assertCounts(helper, chest.container());
        helper.assertValueEqual(menu.getCarried().getCount(), 40, "casts on the cursor");
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        assertCounts(helper, chest.container(), 40);
        helper.succeed();
    }

    /**
     * Whichever dragged slot fills first, the other refuses its share, so that half stays on the
     * cursor. Vanilla keeps dragged slots in a hash set, so which of the two fills is not fixed.
     */
    @GameTest(template = "empty")
    public static void dragSplittingKeepsOneStackAndLosesNothing(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = open(helper, chest, player);
        menu.setCarried(cast(10));

        drag(menu, player, 0, 1);

        int first = chest.container().getItem(0).getCount();
        int second = chest.container().getItem(1).getCount();
        helper.assertTrue(Math.max(first, second) == 5 && Math.min(first, second) == 0,
                "expected five casts in exactly one slot, got " + first + " and " + second);
        helper.assertValueEqual(menu.getCarried().getCount(), 5, "casts left on the cursor");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void shiftClickStacksInAndOut(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(40));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(9, cast(64));
        ChestMenu menu = open(helper, chest, player);

        menu.clicked(FIRST_PLAYER_SLOT, 0, ContainerInput.QUICK_MOVE, player);
        assertCounts(helper, chest.container(), 64, 40);
        helper.assertValueEqual(player.getInventory().countItem(cast(1).getItem()), 0, "casts left on the player");

        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
        assertCounts(helper, chest.container());
        helper.assertValueEqual(player.getInventory().countItem(cast(1).getItem()), 104, "casts on the player");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void numberKeySwapFollowsTheSameRule(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(10));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = open(helper, chest, player);
        player.getInventory().setItem(0, cast(5));

        menu.clicked(1, 0, ContainerInput.SWAP, player); // the free slot: refused while slot 0 has room
        assertCounts(helper, chest.container(), 10);
        menu.clicked(0, 0, ContainerInput.SWAP, player);
        assertCounts(helper, chest.container(), 5);
        helper.assertValueEqual(player.getInventory().getItem(0).getCount(), 10, "casts swapped to the hotbar");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyTheLastCastCanBeSwappedForAPattern(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(3), new ItemStack(ForgeweaveItems.CAST_SHOVEL_HEAD.get()));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ChestMenu menu = open(helper, chest, player);
        menu.setCarried(pattern(2));

        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        helper.assertTrue(menu.getCarried().is(pattern(1).getItem()), "a second cast is still there: no swap");
        chest.container().setItem(1, ItemStack.EMPTY);
        menu.clicked(1, 0, ContainerInput.PICKUP, player);
        helper.assertTrue(menu.getCarried().is(pattern(1).getItem()), "a pattern must not sit beside a cast");
        menu.clicked(0, 0, ContainerInput.PICKUP, player);

        assertCounts(helper, chest.container(), 2);
        helper.assertTrue(chest.container().getItem(0).is(pattern(1).getItem()), "expected the patterns in the chest");
        helper.assertTrue(menu.getCarried().is(cast(1).getItem()) && menu.getCarried().getCount() == 3,
                "expected the three casts on the cursor, got " + menu.getCarried());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void renamedPatternsKeepTheirOwnStack(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, pattern(3));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(9, renamed(pattern(2)));
        player.getInventory().setItem(10, renamed(pattern(2)));
        ChestMenu menu = open(helper, chest, player);

        menu.clicked(FIRST_PLAYER_SLOT, 0, ContainerInput.QUICK_MOVE, player);
        menu.clicked(FIRST_PLAYER_SLOT + 1, 0, ContainerInput.QUICK_MOVE, player);

        assertCounts(helper, chest.container(), 3, 4);
        helper.succeed();
    }

    // ------------------------------------------------------------------ item in hand, hoppers and pipes

    @GameTest(template = "empty")
    public static void rightClickInsertsTheWholeHeldStack(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(60));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, cast(10));

        helper.assertTrue(chest.insertHeldItem(player, InteractionHand.MAIN_HAND), "expected an insert");

        assertCounts(helper, chest.container(), 64, 6);
        helper.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "expected an empty hand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void itemHandlerReturnsTheRightRemainder(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(60));
        ResourceHandler<ItemResource> handler = handler(helper, POS);

        helper.assertValueEqual(TransferBridge.insert(handler, 1, cast(10), true).getCount(), 10, "simulated, new slot too early");
        helper.assertValueEqual(TransferBridge.insert(handler, 1, cast(10), false).getCount(), 10, "new slot too early");
        helper.assertValueEqual(TransferBridge.insert(handler, 0, cast(10), true).getCount(), 6, "simulated remainder");
        assertCounts(helper, chest.container(), 60);
        helper.assertValueEqual(TransferBridge.insert(handler, 0, cast(10), false).getCount(), 6, "remainder");
        assertCounts(helper, chest.container(), 64);
        helper.assertValueEqual(TransferBridge.insert(handler, 0, cast(6), false).getCount(), 6, "full slot");
        helper.assertValueEqual(TransferBridge.insert(handler, 1, pattern(6), false).getCount(), 6, "a pattern beside casts");
        helper.assertValueEqual(TransferBridge.insert(handler, 1, cast(6), true).getCount(), 0, "simulated new slot");
        helper.assertValueEqual(TransferBridge.insert(handler, 1, cast(6), false).getCount(), 0, "new slot once full");
        assertCounts(helper, chest.container(), 64, 6);
        helper.assertValueEqual(TransferBridge.extract(handler, 0, 5, true).getCount(), 5, "simulated extract");
        helper.assertValueEqual(TransferBridge.extract(handler, 0, 5, false).getCount(), 5, "extract");
        assertCounts(helper, chest.container(), 59, 6);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aHopperGrowsTheExistingStack(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(1));
        helper.setBlock(POS.above(), Blocks.HOPPER);
        HopperBlockEntity hopper = helper.getBlockEntity(POS.above(), HopperBlockEntity.class);
        hopper.setItem(0, cast(3));

        helper.succeedWhen(() -> {
            helper.assertTrue(hopper.isEmpty(), "expected the hopper to drain");
            assertCounts(helper, chest.container(), 4);
        });
    }

    @GameTest(template = "empty")
    public static void aChestAtTheSlotCapStillFillsItsStacks(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS);
        for (int i = 0; i < ChestBlockEntity.MAX_SLOTS; i++) {
            chest.container().setItem(i, cast(i == 100 ? 60 : 64));
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, cast(10));

        chest.insertHeldItem(player, InteractionHand.MAIN_HAND);

        helper.assertValueEqual(chest.container().getItem(100).getCount(), 64, "the one stack with room");
        helper.assertValueEqual(chest.container().getContainerSize(), ChestBlockEntity.MAX_SLOTS, "capacity");
        helper.assertValueEqual(player.getItemInHand(InteractionHand.MAIN_HAND).getCount(), 6, "casts left in hand");
        helper.succeed();
    }

    // ------------------------------------------------------------------ station side panels

    /** Shift-clicking the output stamps every blank, one pattern per blank, onto the stored stack. */
    @GameTest(template = "empty")
    public static void theStencilTableStampsOntoTheStoredStack(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, CHEST, pattern(62));
        helper.setBlock(POS, ForgeweaveBlocks.STENCIL_TABLE.get());
        StencilTableBlockEntity station = helper.getBlockEntity(POS, StencilTableBlockEntity.class);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        StencilTableMenu menu = (StencilTableMenu) station.createMenu(0, player.getInventory(), player);
        menu.getSlot(StencilTableMenu.INPUT_SLOT).set(new ItemStack(ForgeweaveItems.PATTERN_BLANK.get(), 5));
        menu.clickMenuButton(player, 0);

        menu.clicked(StencilTableMenu.OUTPUT_SLOT, 0, ContainerInput.QUICK_MOVE, player);

        assertCounts(helper, chest.container(), 64, 3);
        helper.assertTrue(menu.getSlot(StencilTableMenu.INPUT_SLOT).getItem().isEmpty(), "expected five blanks spent");
        helper.succeed();
    }

    /** A merge through a side panel edits the live stack, so the chest has to be told to save itself. */
    @GameTest(template = "empty")
    public static void shiftClickThroughTheCraftingStationMarksTheChestChanged(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, CHEST, cast(60));
        helper.setBlock(POS, ForgeweaveBlocks.CRAFTING_STATION.get());
        CraftingStationBlockEntity station = helper.getBlockEntity(POS, CraftingStationBlockEntity.class);
        for (int i = 0; i < CraftingStationMenu.GRID_SLOTS; i++) {
            station.container().setItem(i, new ItemStack(Blocks.DIRT)); // so the casts go to the chest
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().setItem(9, cast(3));
        CraftingStationMenu menu = new CraftingStationMenu(0, player.getInventory(), station.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(POS)), handler(helper, CHEST));
        LevelChunk chunk = helper.getLevel().getChunkAt(helper.absolutePos(CHEST));
        chunk.tryMarkSaved();
        helper.assertFalse(chunk.isUnsaved(), "the chunk must start out saved, or this proves nothing");

        menu.clicked(CraftingStationMenu.CONTAINER_SLOTS + menu.sideInventorySlotCount, 0, ContainerInput.QUICK_MOVE, player);

        assertCounts(helper, chest.container(), 63);
        helper.assertTrue(player.getInventory().getItem(9).isEmpty(), "expected the casts to leave the player");
        helper.assertTrue(chunk.isUnsaved(), "expected the merge to mark the chest as changed");
        helper.succeed();
    }

    private static PartBuilderMenu openWorkshop(GameTestHelper helper, Player player) {
        helper.setBlock(POS.south(), ForgeweaveBlocks.STENCIL_TABLE.get());
        helper.setBlock(POS.north(), ForgeweaveBlocks.CRAFTING_STATION.get());
        helper.setBlock(POS, ForgeweaveBlocks.PART_BUILDER.get());
        PartBuilderBlockEntity station = helper.getBlockEntity(POS, PartBuilderBlockEntity.class);
        return (PartBuilderMenu) station.createMenu(0, player.getInventory(), player);
    }

    /** The pattern buttons take one pattern off the stack and stack the loaded one back onto its own kind. */
    @GameTest(template = "empty")
    public static void thePartBuilderExchangesExactlyOnePattern(GameTestHelper helper) {
        Item shovel = ForgeweaveItems.PATTERN_SHOVEL_HEAD.get();
        ChestBlockEntity chest = place(helper, CHEST, pattern(5), new ItemStack(shovel, 2));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        PartBuilderMenu menu = openWorkshop(helper, player);

        helper.assertTrue(menu.clickMenuButton(player, 0), "load a pickaxe head pattern");
        assertCounts(helper, chest.container(), 4, 2);
        helper.assertTrue(ItemStack.matches(menu.getSlot(PartBuilderMenu.PATTERN_SLOT).getItem(), pattern(1)),
                "expected exactly one pattern to be loaded");
        helper.assertTrue(menu.clickMenuButton(player, 1), "change to a shovel head pattern");
        assertCounts(helper, chest.container(), 5, 1);
        helper.assertTrue(ItemStack.matches(menu.getSlot(PartBuilderMenu.PATTERN_SLOT).getItem(), new ItemStack(shovel)),
                "expected exactly one shovel head pattern to be loaded");
        helper.succeed();
    }

    /** With no room for the loaded pattern the exchange is refused instead of voiding it. */
    @GameTest(template = "empty")
    public static void thePartBuilderRefusesAnExchangeThatWouldLoseThePattern(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, CHEST);
        for (int i = 0; i < ChestBlockEntity.MAX_SLOTS; i++) {
            chest.container().setItem(i, pattern(64));
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        PartBuilderMenu menu = openWorkshop(helper, player);
        ItemStack loaded = new ItemStack(ForgeweaveItems.PATTERN_SHOVEL_HEAD.get());
        menu.getSlot(PartBuilderMenu.PATTERN_SLOT).set(loaded.copy());

        helper.assertFalse(menu.clickMenuButton(player, 0), "expected the exchange to be refused");
        helper.assertTrue(ItemStack.matches(menu.getSlot(PartBuilderMenu.PATTERN_SLOT).getItem(), loaded),
                "expected the loaded pattern to stay put");
        helper.assertValueEqual(chest.container().getItem(0).getCount(), 64, "the chest's stack");
        helper.succeed();
    }

    // ------------------------------------------------------------------ persistence

    @GameTest(template = "empty")
    public static void countsSurviveSaveAndReload(GameTestHelper helper) {
        ChestBlockEntity chest = place(helper, POS, cast(64), cast(7), renamed(cast(3)));

        CompoundTag saved = chest.saveWithFullMetadata(helper.getLevel().registryAccess());
        ChestBlockEntity reloaded = (ChestBlockEntity) BlockEntity.loadStatic(chest.getBlockPos(), chest.getBlockState(),
                saved, helper.getLevel().registryAccess());

        assertCounts(helper, reloaded.container(), 64, 7, 3);
        helper.succeed();
    }

    private static List<ItemEntity> breakChest(GameTestHelper helper) {
        return SpawnCapture.spawnedDuring(helper, ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(4.0D),
                () -> helper.getLevel().destroyBlock(helper.absolutePos(POS), true));
    }

    @GameTest(template = "empty")
    public static void countsSurviveBreakingAndPlacing(GameTestHelper helper) {
        place(helper, POS, cast(64), cast(7));
        List<ItemEntity> drops = breakChest(helper);
        helper.assertValueEqual(drops.size(), 1, "dropped entities");

        ChestBlockEntity placed = place(helper, POS);
        placed.applyComponentsFromItemStack(drops.getFirst().getItem());

        assertCounts(helper, placed.container(), 64, 7);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everyCopySpillsWhenChestsDoNotKeepTheirInventory(GameTestHelper helper) {
        ForgeweaveConfig.CHESTS_KEEP_INVENTORY.set(false);
        try {
            place(helper, POS, cast(64), cast(7));
            int spilled = breakChest(helper).stream().map(ItemEntity::getItem)
                    .filter(stack -> stack.is(cast(1).getItem())).mapToInt(ItemStack::getCount).sum();
            helper.assertValueEqual(spilled, 71, "spilled casts");
        } finally {
            ForgeweaveConfig.CHESTS_KEEP_INVENTORY.set(true);
        }
        helper.succeed();
    }
}
