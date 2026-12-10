package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The tool planner against the real station (issue #1240). Its preview has to be the item the
 * station hands over, component for component, after the plan has gone through its share code; and
 * its one-click assembly has to fill the slots from the inventory, or touch nothing and say which
 * part is missing.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PlannerGameTests {

    @GameTest(template = "empty")
    public static void plannedStatsMatchTheStationsOwnAssembly(GameTestHelper helper) throws Blueprint.InvalidCode {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        record Plan(Block station, ToolAssemblyRecipes.Entry entry, List<String> materials) {}
        List<Plan> plans = List.of(
                new Plan(ForgeweaveBlocks.TOOL_STATION.get(), ToolAssemblyRecipes.BUILT_IN.get(0),
                        List.of("iron", "wood", "stone")),
                new Plan(ForgeweaveBlocks.TOOL_FORGE.get(), ToolAssembly.entryOf(ToolConstants.HAMMER),
                        List.of("iron", "stone", "iron", "iron")),
                new Plan(ForgeweaveBlocks.TOOL_STATION.get(), ToolAssembly.entryOf(ToolConstants.CHESTPLATE),
                        List.of("iron", "iron")));
        int x = 1;
        for (Plan plan : plans) {
            ToolAssemblyRecipes.Entry entry = plan.entry();
            helper.assertTrue(entry.slotCount() == plan.materials().size(),
                    entry.constants().id() + " takes " + entry.slotCount() + " parts");
            ItemStack station = ToolAssembly.assembleAt(helper, player, new BlockPos(x, 1, 1), plan.station(), entry,
                    plan.materials());
            x += 2;

            Blueprint blueprint = new Blueprint(BuiltInRegistries.ITEM.getKey(entry.tool().get()),
                    plan.materials().stream().map(name -> Identifier.fromNamespaceAndPath(Forgeweave.MODID, name))
                            .toList());
            Blueprint shared = Blueprint.decode(blueprint.encode(), Blueprint.ids(helper.getLevel().registryAccess()));
            ItemStack planned = shared.preview(helper.getLevel().registryAccess()).orElseThrow();

            helper.assertFalse(station.isEmpty(), "the station built nothing for " + plan);
            helper.assertTrue(ItemStack.isSameItemSameComponents(planned, station),
                    "planner and station disagree on " + entry.constants().id()
                            + "\nplanned: " + planned.getComponents() + "\nstation: " + station.getComponents());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oneClickAssemblyMovesCarriedPartsIntoTheirSlots(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolStationMenu menu = station(helper, player);
        ToolAssemblyRecipes.Entry pickaxe = ToolAssemblyRecipes.BUILT_IN.get(0);
        Blueprint plan = pickaxePlan(pickaxe);
        for (int i = 0; i < pickaxe.slotCount(); i++) {
            player.getInventory().add(Blueprint.part(pickaxe, i, plan.materials().get(i)));
        }
        player.getInventory().add(Blueprint.part(pickaxe, 0, plan.materials().get(1))); // a decoy: wrong material

        List<Integer> missing = menu.fillFromBlueprint(player, plan);

        helper.assertTrue(missing.isEmpty(), "every part was carried, yet " + missing + " were reported missing");
        for (int i = 0; i < pickaxe.slotCount(); i++) {
            ItemStack inSlot = menu.getSlot(i).getItem();
            helper.assertTrue(ItemStack.isSameItemSameComponents(inSlot, Blueprint.part(pickaxe, i, plan.materials().get(i))),
                    "slot " + i + " holds " + inSlot);
        }
        helper.assertTrue(menu.getSelectedTab() == ToolStationTabs.indexOfTool(pickaxe.tool().get()),
                "the fill should select the pickaxe tab");
        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().is(pickaxe.tool().get()),
                "the filled station should offer the pickaxe");
        long left = player.getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).count();
        helper.assertTrue(left == 1, "only the decoy head should stay in the inventory, found " + left + " stacks");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oneClickAssemblyWithAPartMissingMovesNothing(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ToolStationMenu menu = station(helper, player);
        ToolAssemblyRecipes.Entry pickaxe = ToolAssemblyRecipes.BUILT_IN.get(0);
        Blueprint plan = pickaxePlan(pickaxe);
        player.getInventory().add(Blueprint.part(pickaxe, 0, plan.materials().get(0)));
        player.getInventory().add(Blueprint.part(pickaxe, 1, plan.materials().get(1)));

        List<Integer> missing = menu.fillFromBlueprint(player, plan);

        helper.assertTrue(missing.equals(List.of(2)), "the handle should be reported missing, got " + missing);
        for (int i = 0; i < ToolStationMenu.INPUT_SLOTS; i++) {
            helper.assertTrue(menu.getSlot(i).getItem().isEmpty(), "slot " + i + " should stay empty");
        }
        long carried = player.getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).count();
        helper.assertTrue(carried == 2, "both carried parts should stay in the inventory, found " + carried);
        helper.succeed();
    }

    private static Blueprint pickaxePlan(ToolAssemblyRecipes.Entry pickaxe) {
        return new Blueprint(BuiltInRegistries.ITEM.getKey(pickaxe.tool().get()), List.of(
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "iron"),
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "wood"),
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "stone")));
    }

    private static ToolStationMenu station(GameTestHelper helper, Player player) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(pos, ToolStationBlockEntity.class);
        return ToolAssembly.menu(helper, player, pos, blockEntity);
    }
}
