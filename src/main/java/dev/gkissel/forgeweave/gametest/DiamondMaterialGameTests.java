package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.tool.ToolConstants;

/** Diamond as a material (issue #1710): carved, worn, repaired and modified with diamonds, and never melted. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class DiamondMaterialGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final ResourceLocation DIAMOND = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "diamond");

    /** One diamond is one ingot's worth, so 24 pay for a set as in vanilla, and none is left over as shards. */
    @GameTest(template = "empty")
    public static void aDiamondSetIsCarvedFrom24DiamondsAndWorn(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        List<Item> patterns = List.of(ForgeweaveItems.PATTERN_PLATING_HELMET.get(), ForgeweaveItems.PATTERN_PLATING_CHESTPLATE.get(),
                ForgeweaveItems.PATTERN_PLATING_LEGGINGS.get(), ForgeweaveItems.PATTERN_PLATING_BOOTS.get());
        int[] diamonds = {3, 6, 5, 2};
        for (int i = 0; i < patterns.size(); i++) {
            assertCarves(helper, player, patterns.get(i), diamonds[i]);
        }
        assertCarves(helper, player, ForgeweaveItems.PATTERN_MAILLE.get(), 2);
        assertCarves(helper, player, ForgeweaveItems.PATTERN_PICKAXE_HEAD.get(), 2);

        List<EquipmentSlot> slots = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
        for (int i = 0; i < slots.size(); i++) {
            player.setItemSlot(slots.get(i), ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                    ToolAssembly.entryOf(ToolConstants.ARMOR.get(i)), List.of("diamond", "diamond")));
        }
        player.doTick();
        helper.assertTrue(player.getAttributeValue(Attributes.ARMOR) == 20.0
                        && player.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 8.0,
                "a diamond set must protect like vanilla's, got " + player.getAttributeValue(Attributes.ARMOR) + " and "
                        + player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        helper.succeed();
    }

    private static void assertCarves(GameTestHelper helper, Player player, Item pattern, int diamonds) {
        ItemStack part = ArmorPartGameTests.craft(helper, player, pattern, new ItemStack(Items.DIAMOND, diamonds));
        helper.assertTrue(DIAMOND.equals(part.get(ForgeweaveDataComponents.MATERIAL.get())),
                diamonds + " diamonds must pay for " + pattern + ", got " + part);
        helper.assertTrue(ArmorPartGameTests.craft(helper, player, pattern, new ItemStack(Items.DIAMOND, diamonds - 1)).isEmpty(),
                diamonds - 1 + " diamonds must not pay for " + pattern);
    }

    /** Worn, a diamond tool is repaired by a diamond. Whole, it takes the same diamond as the modifier. */
    @GameTest(template = "empty")
    public static void aDiamondRepairsAWornDiamondToolAndModifiesAWholeOne(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, STATION, "diamond", "diamond", "diamond");
        helper.assertTrue(pickaxe.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState())
                        && !pickaxe.isCorrectToolForDrops(ForgeweaveBlocks.COBALT_ORE.get().defaultBlockState()),
                "a diamond head mines obsidian and not cobalt");

        ItemStack worn = pickaxe.copy();
        worn.setDamageValue(500);
        ItemStack repaired = withDiamond(helper, player, worn);
        helper.assertTrue(repaired.getDamageValue() == 0 && ForgeweaveModifiers.entry(repaired, DIAMOND) == null,
                "one diamond must repair the worn pickaxe and add nothing, got " + repaired.getDamageValue() + " damage and "
                        + ForgeweaveModifiers.of(repaired));

        ItemStack modified = withDiamond(helper, player, pickaxe);
        helper.assertTrue(ForgeweaveModifiers.entry(modified, DIAMOND) != null
                        && modified.getMaxDamage() == pickaxe.getMaxDamage() + 500,
                "the whole pickaxe must take the modifier and its 500 durability, got " + modified.getMaxDamage());
        helper.assertFalse(modified.isCorrectToolForDrops(ForgeweaveBlocks.COBALT_ORE.get().defaultBlockState()),
                "the modifier stops at the level a diamond head has already");
        helper.succeed();
    }

    private static ItemStack withDiamond(GameTestHelper helper, Player player, ItemStack tool) {
        ToolStationBlockEntity station = helper.getBlockEntity(STATION);
        station.container().clearContent();
        station.container().setItem(ToolStationMenu.HEAD_SLOT, tool);
        station.container().setItem(ToolStationMenu.HEAD_SLOT + 1, new ItemStack(Items.DIAMOND));
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, station);
        menu.broadcastChanges();
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        station.container().clearContent();
        helper.assertFalse(output.isEmpty(), "the station must take a diamond on " + tool);
        return output;
    }

    /** Diamonds, their ore and block, and every diamond part stay solid. */
    @GameTest(template = "empty")
    public static void nothingMadeOfDiamondMelts(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        for (Item item : List.of(Items.DIAMOND, Items.DIAMOND_BLOCK, Items.DIAMOND_ORE, Items.DEEPSLATE_DIAMOND_ORE)) {
            helper.assertTrue(MeltingRecipe.find(registries, new ItemStack(item)).isEmpty(), item + " must not melt");
        }
        Material diamond = registries.registryOrThrow(Material.REGISTRY).getOrThrow(ResourceKey.create(Material.REGISTRY, DIAMOND));
        PartBuilderRecipes.ENTRIES.stream().map(entry -> entry.part().get()).filter(part -> diamond.hasStatsFor(part.kind()))
                .forEach(part -> helper.assertTrue(
                        MeltingRecipe.find(registries, ToolAssembly.part(part, "diamond")).isEmpty(), part + " must not melt"));
        helper.succeed();
    }
}
