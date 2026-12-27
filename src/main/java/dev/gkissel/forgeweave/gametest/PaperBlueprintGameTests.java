package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.BlueprintItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.MakeBlueprintPayload;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.PlannedModifier;
import dev.gkissel.forgeweave.planner.Blueprint;

/**
 * The paper blueprint (issue #1559) from the server's side: one paper buys one sheet, a request that
 * should not go through changes nothing, and the sheet gives its plan back whole.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PaperBlueprintGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void onePaperBuysOneSheetWithThePlanOnIt(GameTestHelper helper) {
        Player player = atStation(helper, GameType.SURVIVAL);
        player.getInventory().add(new ItemStack(Items.PAPER, 3));
        Blueprint plan = pickaxe(new PlannedModifier(id("haste"), 2));

        helper.assertTrue(make(player, plan.encode()), "a possible plan and paper make a sheet");

        helper.assertValueEqual(count(player, Items.PAPER), 2, "paper left");
        helper.assertValueEqual(count(player, ForgeweaveItems.BLUEPRINT.get()), 1, "sheets made");
        helper.assertTrue(player.getInventory().getNonEquipmentItems().stream()
                        .anyMatch(stack -> plan.equals(stack.get(ForgeweaveDataComponents.BLUEPRINT.get()))),
                "the sheet should hold the plan");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aRequestThatShouldFailChangesNothing(GameTestHelper helper) {
        Player player = atStation(helper, GameType.SURVIVAL);
        Blueprint plan = pickaxe();
        helper.assertFalse(make(player, plan.encode()), "no paper, no sheet");

        player.getInventory().add(new ItemStack(Items.PAPER, 3));
        ToolStationMenu menu = (ToolStationMenu) player.containerMenu;
        helper.assertFalse(MakeBlueprintPayload.make(player, menu.containerId + 1, plan.encode()), "another menu's id");
        helper.assertFalse(make(player, "fwb1:!!!"), "a forged code");
        helper.assertFalse(make(player, new Blueprint(plan.tool(), List.of(id("iron"), id("iron"))).encode()),
                "the wrong number of parts");
        helper.assertFalse(make(player, plan.with(0, id("nothing_by_this_name")).encode()), "an unknown material");
        helper.assertFalse(make(player, pickaxe(new PlannedModifier(id("haste"), 4)).encode()),
                "more modifiers than a new pickaxe holds");
        helper.assertFalse(make(player, pickaxe(new PlannedModifier(id("nothing_by_this_name"), 1)).encode()),
                "an unknown modifier");

        player.snapTo(player.position().add(40, 0, 0));
        helper.assertFalse(make(player, plan.encode()), "too far from the station");
        atStation(helper, player);
        player.containerMenu = player.inventoryMenu;
        helper.assertFalse(make(player, plan.encode()), "no station open");

        helper.assertValueEqual(count(player, Items.PAPER), 3, "paper after every refusal");
        helper.assertValueEqual(count(player, ForgeweaveItems.BLUEPRINT.get()), 0, "sheets after every refusal");
        helper.succeed();
    }

    /** Creative Flight ends up in Elytra Flight's place (issue #1498), and the sheet still names both to bring. */
    @GameTest(template = "empty")
    public static void aSheetKeepsAModifierThatIsReplacedOnTheWay(GameTestHelper helper) {
        Player player = atStation(helper, GameType.SURVIVAL);
        player.getInventory().add(new ItemStack(Items.PAPER));
        Blueprint plan = ModifierPlanGameTests.chestplate(new PlannedModifier(id("elytra_flight"), 1),
                new PlannedModifier(id("creative_flight"), 1));

        helper.assertTrue(make(player, plan.encode()), "both together are a possible plan");

        List<String> lines = tooltip(helper, BlueprintItem.of(plan));
        helper.assertTrue(lines.containsAll(List.of("Elytra Flight", "Creative Flight")), "both flights, got " + lines);
        helper.succeed();
    }

    /** Every slot full, and the paper in a stack that does not empty: the sheet lands on the floor. */
    @GameTest(template = "empty")
    public static void aSheetWithNoRoomIsDroppedNotLost(GameTestHelper helper) {
        Player player = atStation(helper, GameType.SURVIVAL);
        for (int i = 0; i < player.getInventory().getNonEquipmentItems().size(); i++) {
            player.getInventory().getNonEquipmentItems().set(i, new ItemStack(i == 0 ? Items.PAPER : Items.DIRT, 64));
        }

        helper.assertTrue(make(player, pickaxe().encode()), "a full inventory does not stop it");

        helper.assertValueEqual(count(player, Items.PAPER), 63, "paper left");
        helper.assertValueEqual(count(player, ForgeweaveItems.BLUEPRINT.get()), 0, "sheets in a full inventory");
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                player.getBoundingBox().inflate(4), entity -> entity.getItem().is(ForgeweaveItems.BLUEPRINT.get()));
        helper.assertValueEqual(dropped.stream().mapToInt(entity -> entity.getItem().getCount()).sum(), 1, "sheets dropped");
        dropped.forEach(ItemEntity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeModeKeepsItsPaper(GameTestHelper helper) {
        Player player = atStation(helper, GameType.CREATIVE);
        player.getAbilities().instabuild = true; // a mock player never gets its game mode's abilities
        helper.assertTrue(make(player, pickaxe().encode()), "creative needs no paper");
        player.getInventory().add(new ItemStack(Items.PAPER, 3));
        helper.assertTrue(make(player, pickaxe().encode()), "and spends none");
        helper.assertValueEqual(count(player, Items.PAPER), 3, "paper left");
        helper.assertValueEqual(count(player, ForgeweaveItems.BLUEPRINT.get()), 2, "sheets made");
        helper.succeed();
    }

    /** The sheet is read from either hand, and loading the station's parts from its plan leaves it there. */
    @GameTest(template = "empty")
    public static void aSheetInHandLoadsTheStationAndIsNotSpent(GameTestHelper helper) {
        Player player = atStation(helper, GameType.SURVIVAL);
        Blueprint plan = pickaxe(new PlannedModifier(id("haste"), 1));
        player.setItemInHand(InteractionHand.OFF_HAND, BlueprintItem.of(plan));
        helper.assertTrue(BlueprintItem.held(player).equals(Optional.of(plan)), "the off hand's sheet is read");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ForgeweaveItems.BLUEPRINT.get()));
        helper.assertTrue(BlueprintItem.held(player).equals(Optional.of(plan)), "a blank sheet is no plan");

        for (int i = 0; i < plan.materials().size(); i++) {
            player.getInventory().add(Blueprint.part(plan.entry().orElseThrow(), i, plan.materials().get(i)));
        }
        ToolStationMenu menu = (ToolStationMenu) player.containerMenu;
        helper.assertTrue(menu.fillFromBlueprint(player, plan).isEmpty(), "all the parts are carried");
        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(ForgeweaveItems.TOOL_PICKAXE.get()),
                "the station should offer the pickaxe");
        helper.assertTrue(plan.equals(player.getOffhandItem().get(ForgeweaveDataComponents.BLUEPRINT.get())),
                "the sheet stays in the hand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSheetNamesWhatThisWorldLacksAndKeepsTheRest(GameTestHelper helper) {
        Blueprint plan = new Blueprint(pickaxe().tool(),
                List.of(id("iron"), Identifier.fromNamespaceAndPath("othermod", "mithril"), id("wood")),
                List.of(new PlannedModifier(id("haste"), 1),
                        new PlannedModifier(Identifier.fromNamespaceAndPath("othermod", "frost"), 1)));

        List<String> lines = tooltip(helper, BlueprintItem.of(plan));

        helper.assertTrue(lines.contains("Missing material: othermod:mithril"), "the lost material, got " + lines);
        helper.assertTrue(lines.contains("Missing modifier: othermod:frost"), "the lost modifier, got " + lines);
        helper.assertTrue(lines.contains("Haste") && lines.contains("Iron Pickaxe Head"), "the rest, got " + lines);
        helper.assertTrue(lines.get(lines.size() - 1).equals("Its mod may be gone. Make a new one."), "the advice, got " + lines);

        Blueprint noTool = new Blueprint(Identifier.fromNamespaceAndPath("othermod", "spork"), List.of(id("iron")));
        helper.assertTrue(tooltip(helper, BlueprintItem.of(noTool)).contains("Missing tool: othermod:spork"),
                "a lost tool, got " + tooltip(helper, BlueprintItem.of(noTool)));
        helper.assertTrue(plan.check(helper.getLevel().registryAccess()).isEmpty(), "nothing can build it here");
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    private static List<String> tooltip(GameTestHelper helper, ItemStack stack) {
        return stack.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), null, TooltipFlag.NORMAL).stream()
                .map(Component::getString).toList();
    }

    private static boolean make(Player player, String code) {
        return MakeBlueprintPayload.make(player, player.containerMenu.containerId, code);
    }

    private static int count(Player player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static Player atStation(GameTestHelper helper, GameType mode) {
        helper.setBlock(STATION, ForgeweaveBlocks.TOOL_STATION.get());
        return atStation(helper, helper.makeMockPlayer(mode));
    }

    private static Player atStation(GameTestHelper helper, Player player) {
        player.snapTo(Vec3.atCenterOf(helper.absolutePos(STATION).above()));
        player.containerMenu = ToolAssembly.menu(helper, player, STATION, helper.getBlockEntity(STATION, ToolStationBlockEntity.class));
        return player;
    }

    private static Blueprint pickaxe(PlannedModifier... modifiers) {
        return new Blueprint(BuiltInRegistries.ITEM.getKey(ForgeweaveItems.TOOL_PICKAXE.get()),
                List.of(id("iron"), id("wood"), id("stone")), List.of(modifiers));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }
}
