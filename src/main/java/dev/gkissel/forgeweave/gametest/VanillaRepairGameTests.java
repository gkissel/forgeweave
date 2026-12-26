package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ToolItem;

/** What the vanilla crafting grid, the grindstone and fake players may do with Forgeweave gear and stations. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class VanillaRepairGameTests {

    private VanillaRepairGameTests() {
    }

    /**
     * Issue #1507: two damaged tools of one kind came out of a crafting grid as one tool with no parts,
     * and both originals were spent. Every tool, weapon, shield and armor piece has to refuse, in the
     * grid and in the grindstone. The iron sword shows the vanilla recipe itself still works.
     */
    @GameTest(template = "empty")
    public static void twoDamagedPiecesOfGearNeverMerge(GameTestHelper helper) {
        helper.assertFalse(grid(helper, Items.IRON_SWORD).isEmpty(), "two damaged iron swords must still combine");
        helper.assertFalse(grindstone(helper, Items.IRON_SWORD).isEmpty(), "a grindstone must still merge iron swords");

        List<Item> gear = BuiltInRegistries.ITEM.stream()
                .filter(item -> item instanceof ToolItem || item instanceof ArmorPieceItem)
                .toList();
        helper.assertTrue(gear.size() > 30, "expected the whole gear roster, got " + gear.size());
        for (Item item : gear) {
            helper.assertTrue(grid(helper, item).isEmpty(), "two damaged " + item + " must not combine in a grid");
            helper.assertTrue(grindstone(helper, item).isEmpty(), "two damaged " + item + " must not merge in a grindstone");
        }
        helper.succeed();
    }

    /** Issue #1508: automation mods click blocks with a fake player, and every station threw. */
    @GameTest(template = "empty")
    public static void aFakePlayerCanClickEveryStation(GameTestHelper helper) {
        FakePlayer fake = new FakePlayer(helper.getLevel(), new GameProfile(
                UUID.nameUUIDFromBytes("forgeweave:station-faketest".getBytes()), "[forgeweave-station-test]"));
        BlockPos pos = new BlockPos(1, 1, 1);
        for (Block station : List.<Block>of(ForgeweaveBlocks.TOOL_STATION.get(), ForgeweaveBlocks.TOOL_FORGE.get(),
                ForgeweaveBlocks.PART_BUILDER.get(), ForgeweaveBlocks.STENCIL_TABLE.get(),
                ForgeweaveBlocks.CRAFTING_STATION.get(), ForgeweaveBlocks.MODIFIER_WORKTABLE.get(),
                ForgeweaveBlocks.PATTERN_CHEST.get(), ForgeweaveBlocks.PART_CHEST.get(),
                ForgeweaveBlocks.ENERGIZED_TANK.get())) {
            helper.setBlock(pos, station);
            helper.useBlock(pos, fake);
            helper.assertTrue(fake.containerMenu == fake.inventoryMenu, "a fake player has no screen to open at " + station);
        }
        helper.succeed();
    }

    private static ItemStack damaged(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.MAX_DAMAGE, 100);
        stack.setDamageValue(50);
        return stack;
    }

    private static ItemStack grid(GameTestHelper helper, Item item) {
        CraftingInput input = CraftingInput.of(2, 1, List.of(damaged(item), damaged(item)));
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    private static ItemStack grindstone(GameTestHelper helper, Item item) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        GrindstoneMenu menu = new GrindstoneMenu(0, player.getInventory(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(BlockPos.ZERO)));
        menu.getSlot(0).set(damaged(item));
        menu.getSlot(1).set(damaged(item));
        return menu.getSlot(2).getItem();
    }
}
