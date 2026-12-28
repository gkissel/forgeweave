package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolStationMenu;

/**
 * One pickaxe from the Tool Station to its repair, through the game's own block breaking. Other tests cover
 * each step in more depth. This one runs on both loaders and fails when any step stops leading to the next.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public final class PickaxeLifeGameTests {
    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos ROCK = new BlockPos(3, 1, 1);

    @GameTest(template = "empty")
    public static void isBuiltMinesWearsOutAndIsRepaired(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(helper.absoluteVec(Vec3.atBottomCenterOf(ROCK.east())));

        // Built. The stone head's Cheapskate takes a fifth of its durability: 160 becomes 128.
        ItemStack built = ToolAssembly.pickaxe(helper, player, STATION, "stone", "wood", "wood");
        helper.assertTrue(built.is(ForgeweaveItems.TOOL_PICKAXE.get()), "the station must build a pickaxe, got " + built);
        helper.assertValueEqual(built.get(DataComponents.MAX_DAMAGE), 128, "durability with Cheapskate");
        player.setItemInHand(InteractionHand.MAIN_HAND, built);
        ItemStack pickaxe = player.getMainHandItem();

        // Mines: faster than a hand, at one durability a block, and the block drops what a pickaxe gets from it.
        float withIt = player.getDestroySpeed(Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertTrue(withIt > player.getDestroySpeed(Blocks.STONE.defaultBlockState()), "the pickaxe must speed up mining stone");
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        mine(helper, player, Blocks.STONE);
        helper.assertValueEqual(pickaxe.getDamageValue(), 1, "damage after one block");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds().inflate(1)).stream()
                .anyMatch(drop -> drop.getItem().is(Items.COBBLESTONE)), "stone mined with it must drop cobblestone");

        // Wears out, and stays in the hand as a broken tool that harvests nothing.
        pickaxe.setDamageValue(126);
        mine(helper, player, Blocks.STONE);
        helper.assertTrue(ToolItem.isBroken(pickaxe), "the last point of durability must break it");
        helper.assertTrue(player.getMainHandItem() == pickaxe && !pickaxe.isEmpty(), "a broken tool is never destroyed");
        helper.assertFalse(pickaxe.isCorrectToolForDrops(Blocks.STONE.defaultBlockState()), "a broken tool harvests nothing");

        // Repaired, with one cobblestone at the station.
        ToolStationBlockEntity station = helper.getBlockEntity(STATION);
        station.container().setItem(0, pickaxe.copy());
        station.container().setItem(1, new ItemStack(Items.COBBLESTONE));
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, station);
        menu.broadcastChanges();
        ItemStack repaired = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, repaired);
        helper.assertFalse(ToolItem.isBroken(repaired), "a repair must make it whole again");
        helper.assertValueEqual(repaired.getDamageValue(), 7, "damage after one cobblestone");
        player.setItemInHand(InteractionHand.MAIN_HAND, repaired);
        mine(helper, player, Blocks.STONE);
        helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 8, "damage after mining with the repaired tool");
        helper.succeed();
    }

    private static void mine(GameTestHelper helper, ServerPlayer player, Block block) {
        helper.setBlock(ROCK, block);
        player.gameMode.destroyBlock(helper.absolutePos(ROCK));
        helper.assertBlockNotPresent(block, ROCK);
    }

    private PickaxeLifeGameTests() {}
}
