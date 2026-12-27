package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.saveddata.maps.MapId;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CraftingStationBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.menu.CraftingStationMenu;

/**
 * The Crafting Station reports a craft as vanilla's crafting table does: the crafted statistic, NeoForge's
 * {@code ItemCraftedEvent}, the recipe trigger and the recipe unlock, each once a craft.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class CraftingStationReportGameTests {
    private static final int OUTPUT = CraftingStationMenu.GRID_SLOTS;

    @GameTest(template = "empty")
    public static void oneClickReportsOneCraft(GameTestHelper helper) {
        try (Report report = new Report(helper)) {
            report.menu.getSlot(0).set(new ItemStack(Items.OAK_LOG, 2));
            report.menu.broadcastChanges();
            report.menu.clicked(OUTPUT, 0, ClickType.PICKUP, report.player);
            report.assertCrafts(1, Items.OAK_PLANKS, 4);
            helper.assertTrue(report.menu.getCarried().has(DataComponents.CUSTOM_NAME), "the planks on the cursor must carry the listener's mark");
            helper.assertValueEqual(report.menu.getSlot(0).getItem().getCount(), 1, "logs left");
        }
        helper.succeed();
    }

    /** Swapping the result into a hotbar slot goes through another branch of the click than taking it. */
    @GameTest(template = "empty")
    public static void aHotbarKeyReportsOneCraft(GameTestHelper helper) {
        try (Report report = new Report(helper)) {
            report.menu.getSlot(0).set(new ItemStack(Items.OAK_LOG, 2));
            report.menu.broadcastChanges();
            report.menu.clicked(OUTPUT, 3, ClickType.SWAP, report.player);
            report.assertCrafts(1, Items.OAK_PLANKS, 4);
            helper.assertTrue(report.player.getInventory().getItem(3).is(Items.OAK_PLANKS), "the planks must be in the hotbar");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aShiftClickReportsEachCraftOfTheBatch(GameTestHelper helper) {
        try (Report report = new Report(helper)) {
            report.menu.getSlot(0).set(new ItemStack(Items.OAK_LOG, 3));
            report.menu.broadcastChanges();
            report.menu.clicked(OUTPUT, 0, ClickType.QUICK_MOVE, report.player);
            report.assertCrafts(3, Items.OAK_PLANKS, 4);
            helper.assertValueEqual(report.marked(Items.OAK_PLANKS), 12, "marked planks in the inventory");
            helper.assertTrue(report.menu.getSlot(0).getItem().isEmpty(), "three crafts take three logs");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aRecipeThatLeavesRemaindersReportsOnce(GameTestHelper helper) {
        for (ClickType click : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE)) {
            try (Report report = new Report(helper)) {
                Item[] cake = {Items.MILK_BUCKET, Items.MILK_BUCKET, Items.MILK_BUCKET, Items.SUGAR, Items.EGG, Items.SUGAR,
                        Items.WHEAT, Items.WHEAT, Items.WHEAT};
                for (int i = 0; i < cake.length; i++) {
                    report.menu.getSlot(i).set(new ItemStack(cake[i]));
                }
                report.menu.broadcastChanges();
                report.menu.clicked(OUTPUT, 0, click, report.player);
                report.assertCrafts(1, Items.CAKE, 1);
                for (int i = 0; i < cake.length; i++) {
                    ItemStack left = report.menu.getSlot(i).getItem();
                    helper.assertTrue(i < 3 ? left.is(Items.BUCKET) && left.getCount() == 1 : left.isEmpty(), click + " left " + left + " in slot " + i);
                }
            }
        }
        helper.succeed();
    }

    /** A map is only enlarged by the item's own crafting hook, and each run of the hook takes a new map id. */
    @GameTest(template = "empty")
    public static void aMapIsEnlargedOnce(GameTestHelper helper) {
        for (ClickType click : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE)) {
            try (Report report = new Report(helper)) {
                ItemStack map = MapItem.create(helper.getLevel(), 0, 0, (byte) 0, true, false);
                for (int i = 0; i < 9; i++) {
                    report.menu.getSlot(i).set(i == 4 ? map : new ItemStack(Items.PAPER));
                }
                report.menu.broadcastChanges();
                MapId before = helper.getLevel().getFreeMapId();
                report.menu.clicked(OUTPUT, 0, click, report.player);
                MapId after = helper.getLevel().getFreeMapId();
                report.assertCrafts(1, Items.FILLED_MAP, 1);
                helper.assertValueEqual(after.id() - before.id() - 1, 1, "map ids taken by " + click);
                ItemStack crafted = click == ClickType.PICKUP ? report.menu.getCarried() : report.player.getInventory().items.stream()
                        .filter(stack -> stack.is(Items.FILLED_MAP)).findFirst().orElse(ItemStack.EMPTY);
                helper.assertValueEqual((int) MapItem.getSavedData(crafted, helper.getLevel()).scale, 1, "scale of the map from " + click);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aFullInventoryReportsNothingAndLosesNothing(GameTestHelper helper) {
        try (Report report = new Report(helper)) {
            for (int i = 0; i < 36; i++) {
                report.player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            }
            report.menu.getSlot(0).set(new ItemStack(Items.OAK_LOG));
            report.menu.broadcastChanges();
            report.menu.clicked(OUTPUT, 0, ClickType.QUICK_MOVE, report.player);
            helper.assertValueEqual(report.events.size(), 0, "crafts reported without room for one");
            helper.assertValueEqual(report.menu.getSlot(0).getItem().getCount(), 1, "logs left");

            ItemStack planks = new ItemStack(Items.OAK_PLANKS, 62);
            report.mark = false; // a marked stack would not merge with these
            report.player.getInventory().setItem(0, planks);
            report.menu.clicked(OUTPUT, 0, ClickType.QUICK_MOVE, report.player);
            report.assertCrafts(1, Items.OAK_PLANKS, 4);
            helper.assertValueEqual(report.player.getInventory().getItem(0).getCount(), 64, "planks in the inventory");
            helper.assertValueEqual(report.dropped, 2, "planks dropped for lack of room");
        }
        helper.succeed();
    }

    /** A station, a player who counts what the station tells them, and a listener on the event other mods use. */
    private static final class Report implements AutoCloseable {
        final GameTestHelper helper;
        final List<ItemStack> events = new ArrayList<>();
        final CountingPlayer player;
        final CraftingStationMenu menu;
        boolean mark = true;
        int dropped;
        private final Consumer<PlayerEvent.ItemCraftedEvent> listener = this::record;

        Report(GameTestHelper helper) {
            this.helper = helper;
            this.player = new CountingPlayer(helper, this);
            BlockPos pos = new BlockPos(1, 2, 1);
            helper.setBlock(pos, ForgeweaveBlocks.CRAFTING_STATION.get());
            CraftingStationBlockEntity station = helper.getBlockEntity(pos);
            this.menu = new CraftingStationMenu(0, player.getInventory(), station.container(),
                    ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(pos)), null);
            NeoForge.EVENT_BUS.addListener(listener);
        }

        private void record(PlayerEvent.ItemCraftedEvent event) {
            if (event.getEntity() == player) {
                events.add(event.getCrafting().copy());
                if (mark) {
                    event.getCrafting().set(DataComponents.CUSTOM_NAME, Component.literal("1"));
                }
            }
        }

        void assertCrafts(int crafts, Item item, int each) {
            helper.assertValueEqual(events.size(), crafts, "crafting events for " + item);
            helper.assertTrue(events.stream().allMatch(stack -> stack.is(item) && stack.getCount() == each),
                    "every event must name " + each + " " + item + ", got " + events);
            helper.assertValueEqual(player.crafted(item), crafts * each, "crafted statistic for " + item);
            helper.assertValueEqual(player.triggers, crafts, "recipe triggers for " + item);
            helper.assertTrue(player.unlocks <= crafts, "recipe unlocks for " + item + ": " + player.unlocks);
        }

        int marked(Item item) {
            return player.getInventory().items.stream().filter(stack -> stack.is(item) && stack.has(DataComponents.CUSTOM_NAME))
                    .mapToInt(ItemStack::getCount).sum();
        }

        @Override
        public void close() {
            NeoForge.EVENT_BUS.unregister(listener);
        }
    }

    private static final class CountingPlayer extends Player {
        private final Report report;
        private final List<Stat<?>> stats = new ArrayList<>();
        private final List<Integer> amounts = new ArrayList<>();
        int triggers;
        int unlocks;

        CountingPlayer(GameTestHelper helper, Report report) {
            super(helper.getLevel(), BlockPos.ZERO, 0.0F, new GameProfile(UUID.randomUUID(), "test-crafter"));
            this.report = report;
        }

        int crafted(Item item) {
            int sum = 0;
            for (int i = 0; i < stats.size(); i++) {
                sum += stats.get(i) == Stats.ITEM_CRAFTED.get(item) ? amounts.get(i) : 0;
            }
            return sum;
        }

        @Override
        public void awardStat(Stat<?> stat, int amount) {
            stats.add(stat);
            amounts.add(amount);
        }

        @Override
        public void triggerRecipeCrafted(RecipeHolder<?> recipe, List<ItemStack> items) {
            triggers++;
        }

        @Override
        public int awardRecipes(Collection<RecipeHolder<?>> recipes) {
            unlocks++;
            return recipes.size();
        }

        @Override
        public ItemEntity drop(ItemStack stack, boolean thrown) {
            report.dropped += stack.getCount();
            return null;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }
}
