package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.GrantedEnchantments;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * Issue #1368: every Forgeweave ore follows vanilla's ore loot. A plain pickaxe gets the one base
 * drop, Fortune adds the ore bonus, and Silk Touch takes the ore block. Forgeweave's own Luck and
 * Silky modifiers grant those as real enchantments, so a modified Forgeweave pickaxe gets the same.
 *
 * <p>The Fortune checks are statistical: {@code BREAKS} mines per ore, against bounds the vanilla
 * curve misses only with negligible odds (Fortune III averages 2.2 per break, Fortune I 1.33).
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class OreLootGameTests {

    private static final int BREAKS = 200;
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    private record Ore(Block block, Item drop) {
    }

    private static List<Ore> ores() {
        List<Ore> ores = new ArrayList<>();
        ores.add(new Ore(ForgeweaveBlocks.COBALT_ORE.get(), ForgeweaveItems.RAW_COBALT.get()));
        ores.add(new Ore(ForgeweaveBlocks.ARDITE_ORE.get(), ForgeweaveItems.RAW_ARDITE.get()));
        ores.add(new Ore(ForgeweaveBlocks.BRIMSPAR_ORE.get(), ForgeweaveItems.BRIMSPAR_CRYSTAL.get()));
        for (TrackBOre ore : TrackBOre.ALL) {
            ores.add(new Ore(ForgeweaveBlocks.trackBOre(ore.id()).get(), ore.dropsCrystal()
                    ? ForgeweaveItems.trackBCrystal(ore.id()).get()
                    : ForgeweaveItems.trackBRawItem(ore.id()).get()));
        }
        return ores;
    }

    @GameTest(template = "empty")
    public static void aPlainPickaxeGetsOneBaseDrop(GameTestHelper helper) {
        ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE);
        for (Ore ore : ores()) {
            List<ItemStack> drops = mine(helper, ore.block(), pickaxe);
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(ore.drop()) && drops.get(0).getCount() == 1,
                    ore.block() + " must drop one " + ore.drop() + ", got " + drops);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fortuneThreeDropsMoreOnAverage(GameTestHelper helper) {
        ItemStack pickaxe = enchanted(helper, Enchantments.FORTUNE, 3);
        for (Ore ore : ores()) {
            int total = totalDrops(helper, ore, pickaxe);
            // Vanilla's ore bonus with Fortune III: 1 to 4 per break, mean 2.2.
            helper.assertTrue(total >= BREAKS * 3 / 2 && total <= BREAKS * 4,
                    ore.block() + " with Fortune III gave " + total + " over " + BREAKS + " breaks");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void silkTouchDropsTheOreBlock(GameTestHelper helper) {
        ItemStack pickaxe = enchanted(helper, Enchantments.SILK_TOUCH, 1);
        for (Ore ore : ores()) {
            assertDropsItself(helper, ore, pickaxe);
        }
        helper.succeed();
    }

    /** Luck is how a Forgeweave pickaxe gets Fortune; at 60 lapis it grants Fortune I. */
    @GameTest(template = "empty")
    public static void aLuckPickaxeGetsTheFortuneBonus(GameTestHelper helper) {
        ItemStack lucky = withModifier(helper, "luck", 60);
        helper.assertValueEqual(lucky.getEnchantmentLevel(holder(helper, Enchantments.FORTUNE)), 1, "Luck's Fortune");
        Ore cobalt = ores().get(0);
        int total = totalDrops(helper, cobalt, lucky);
        // Fortune I: 1 or 2 per break, mean 1.33.
        helper.assertTrue(total > BREAKS && total <= BREAKS * 2,
                "a Luck pickaxe gave " + total + " raw cobalt over " + BREAKS + " breaks");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aSilkyPickaxeDropsTheOreBlock(GameTestHelper helper) {
        ItemStack silky = withModifier(helper, "silky", 1);
        assertDropsItself(helper, ores().get(0), silky);
        helper.succeed();
    }

    private static void assertDropsItself(GameTestHelper helper, Ore ore, ItemStack pickaxe) {
        List<ItemStack> drops = mine(helper, ore.block(), pickaxe);
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(ore.block().asItem()) && drops.get(0).getCount() == 1,
                ore.block() + " under Silk Touch must drop itself, got " + drops);
    }

    private static int totalDrops(GameTestHelper helper, Ore ore, ItemStack pickaxe) {
        int total = 0;
        for (int i = 0; i < BREAKS; i++) {
            for (ItemStack drop : mine(helper, ore.block(), pickaxe)) {
                helper.assertTrue(drop.is(ore.drop()), ore.block() + " dropped " + drop);
                total += drop.getCount();
            }
        }
        return total;
    }

    private static List<ItemStack> mine(GameTestHelper helper, Block block, ItemStack tool) {
        BlockState state = block.defaultBlockState();
        ServerLevel level = helper.getLevel();
        BlockPos absolute = helper.absolutePos(POS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(POS, state);
        List<ItemStack> drops = Block.getDrops(state, level, absolute, level.getBlockEntity(absolute), player, tool);
        helper.setBlock(POS, Blocks.AIR);
        return drops;
    }

    private static ItemStack enchanted(GameTestHelper helper, ResourceKey<Enchantment> enchantment, int level) {
        ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE);
        pickaxe.enchant(holder(helper, enchantment), level);
        return pickaxe;
    }

    private static ItemStack withModifier(GameTestHelper helper, String modifier, int level) {
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, helper.makeMockPlayer(GameType.CREATIVE), POS,
                "stone", "wood", "wood");
        ItemStack modified = ModifierApplication.applyLevel(helper.getLevel().registryAccess(), pickaxe,
                ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, modifier), level).output();
        helper.assertTrue(modified != null && !modified.isEmpty(), modifier + " must apply to a stone pickaxe");
        // The Tool Station grants Silky's Silk Touch here (ToolAssemblyRecipes#resolveModifier); applyLevel does not.
        GrantedEnchantments.grantFromModifiers(helper.getLevel().registryAccess(), modified);
        return modified;
    }

    private static net.minecraft.core.Holder<Enchantment> holder(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }
}
