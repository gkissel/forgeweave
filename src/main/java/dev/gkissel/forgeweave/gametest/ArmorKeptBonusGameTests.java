package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.Embossing;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.Worktable;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolLeveling;

/**
 * Issue #1481: armor players already own when the maille and the large plate get numbers of their own.
 * It rises at once where the new rule is better, and keeps what the rule would have taken as a fixed
 * bonus ({@link ArmorStats.Kept}) until the first part swap.
 *
 * <p>The piece most tests use is a heavy chestplate with netherite plating, copper maille and a copper
 * large plate, which loses in all three numbers: 11.2 armor, 3 toughness and 0.1 knockback resistance
 * before, 10.8, 2.25 and 0.075 now.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ArmorKeptBonusGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final float EPSILON = 1.0e-4F;
    /** What the plating alone gave the losing piece. */
    private static final ArmorStats BEFORE = new ArmorStats(8.0F * 1.4F, 3.0F, 0.1F, 592);
    private static final ArmorStats.Kept BONUS = new ArmorStats.Kept(0.4F, 0.75F, 0.025F);

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static ItemStack build(GameTestHelper helper, Player player, ToolConstants.Entry entry, String... materials) {
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                ToolAssembly.entryOf(entry), List.of(materials));
    }

    /** {@link #BEFORE}'s piece as a 1.3.0 save has it: the old numbers and no {@code kept}. */
    private static ItemStack oldPiece(GameTestHelper helper, Player player) {
        ItemStack piece = build(helper, player, ToolConstants.HEAVY_CHESTPLATE, "netherite", "copper", "copper");
        piece.set(ForgeweaveDataComponents.ARMOR_STATS.get(), BEFORE);
        return piece;
    }

    private static ArmorStats tick(GameTestHelper helper, Player player, ItemStack piece) {
        piece.inventoryTick(helper.getLevel(), player, null);
        return stats(piece);
    }

    private static ArmorStats stats(ItemStack piece) {
        return piece.get(ForgeweaveDataComponents.ARMOR_STATS.get());
    }

    private static void assertStats(GameTestHelper helper, ArmorStats expected, ArmorStats.Kept kept, ItemStack piece, String when) {
        ArmorStats got = stats(piece);
        helper.assertTrue(same(expected.armor(), got.armor()) && same(expected.toughness(), got.toughness())
                && same(expected.knockbackResistance(), got.knockbackResistance())
                && expected.durability() == got.durability(), when + ": expected " + expected + ", got " + got);
        ArmorStats.Kept bonus = got.kept().orElse(null);
        helper.assertTrue(bonus != null && same(kept.armor(), bonus.armor()) && same(kept.toughness(), bonus.toughness())
                && same(kept.knockbackResistance(), bonus.knockbackResistance()),
                when + ": expected the kept bonus " + kept + ", got " + bonus);
    }

    private static boolean same(float a, float b) {
        return Math.abs(a - b) < EPSILON;
    }

    /** The station's output for {@code piece} and {@code inputs} in the slots after it, taken. */
    private static ItemStack take(GameTestHelper helper, Player player, ItemStack piece, ItemStack... inputs) {
        helper.setBlock(STATION, ForgeweaveBlocks.TOOL_FORGE.get());
        ToolStationBlockEntity station = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        station.container().clearContent();
        station.container().setItem(ToolStationMenu.HEAD_SLOT, piece.copy());
        for (int i = 0; i < inputs.length; i++) {
            station.container().setItem(i + 1, inputs[i]);
        }
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, station);
        menu.broadcastChanges();
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        helper.assertFalse(output.isEmpty(), "expected the station to take " + List.of(inputs) + " on " + piece
                + (menu.rejection() == null ? "" : "; it says: " + menu.rejection().message().getString()));
        menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, output);
        station.container().clearContent();
        return output;
    }

    private static ItemStack part(int slot, String material) {
        Item item = ToolAssembly.entryOf(ToolConstants.HEAVY_CHESTPLATE).part(slot);
        return ToolAssembly.part(item, material);
    }

    /** Copper plating over netherite maille had none of the netherite's numbers, and now has them. */
    @GameTest(template = "empty")
    public static void anOldPieceRisesAtOnceWhereTheRuleHelps(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack piece = build(helper, player, ToolConstants.CHESTPLATE, "copper", "netherite");
        piece.set(ForgeweaveDataComponents.ARMOR_STATS.get(), new ArmorStats(4.0F, 0.0F, 0.0F, 208));
        tick(helper, player, piece);
        assertStats(helper, new ArmorStats(4.0F, 3.0F, 0.1F, 208), ArmorStats.Kept.NOTHING, piece, "after a tick");
        helper.succeed();
    }

    /** The numbers stay, tick after tick, and so do the attributes the player wears. */
    @GameTest(template = "empty")
    public static void anOldPieceKeepsWhatTheRuleWouldTake(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ItemStack piece = oldPiece(helper, player);
        for (int i = 1; i <= 3; i++) {
            tick(helper, player, piece);
            assertStats(helper, BEFORE, BONUS, piece, "tick " + i);
        }
        player.setItemSlot(EquipmentSlot.CHEST, piece);
        player.tick();
        player.doTick();
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.ARMOR) - BEFORE.armor()) < EPSILON
                && Math.abs(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS) - BEFORE.toughness()) < EPSILON
                && Math.abs(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) - BEFORE.knockbackResistance()) < EPSILON,
                "a worn piece must protect as it did, got " + player.getAttributeValue(Attributes.ARMOR) + ", "
                        + player.getAttributeValue(Attributes.ARMOR_TOUGHNESS) + ", "
                        + player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theBonusSurvivesSavingAndLoading(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        ItemStack piece = oldPiece(helper, player);
        // Once before its first tick, as the update finds it, and twice after.
        for (int i = 0; i < 3; i++) {
            piece = GameTestCompat.parseStack(registries, GameTestCompat.saveStack(registries, piece)).orElseThrow();
            tick(helper, player, piece);
            assertStats(helper, BEFORE, BONUS, piece, "load " + (i + 1));
        }
        helper.succeed();
    }

    /** Nobody can farm it: a swap drops the bonus, and no way back returns it. */
    @GameTest(template = "empty")
    public static void aPartSwapDropsTheBonusForGood(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack ticked = oldPiece(helper, player);
        tick(helper, player, ticked);
        // The second piece goes into the station before it was ever carried.
        for (ItemStack piece : List.of(ticked, oldPiece(helper, player))) {
            ItemStack swapped = take(helper, player, piece, part(1, "iron"));
            ArmorStats rule = new ArmorStats(10.8F, 2.25F, 0.075F, 592);
            assertStats(helper, rule, ArmorStats.Kept.NOTHING, swapped, "right after the swap");
            tick(helper, player, swapped);
            assertStats(helper, rule, ArmorStats.Kept.NOTHING, swapped, "a tick after the swap");
            ItemStack back = take(helper, player, swapped, part(1, "copper"));
            tick(helper, player, back);
            assertStats(helper, rule, ArmorStats.Kept.NOTHING, back, "with the old part back in");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aNewPieceNeverGetsTheBonus(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack piece = build(helper, player, ToolConstants.HEAVY_CHESTPLATE, "netherite", "copper", "copper");
        for (int i = 0; i < 2; i++) {
            tick(helper, player, piece);
            assertStats(helper, new ArmorStats(10.8F, 2.25F, 0.075F, 592), ArmorStats.Kept.NOTHING, piece, "a new piece");
        }
        helper.succeed();
    }

    /** Everything else a player does to a piece leaves the bonus alone, before its first tick and after. */
    @GameTest(template = "empty")
    public static void repairModifiersEmbossingAndLevelingLeaveTheBonusAlone(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (boolean ticked : new boolean[] {false, true}) {
            String when = ticked ? " after a tick" : " before a tick";
            each(helper, player, ticked, "repair" + when, piece -> {
                piece.set(DataComponents.DAMAGE, 300);
                ItemStack repaired = take(helper, player, piece, new ItemStack(Items.NETHERITE_INGOT));
                helper.assertTrue(repaired.getDamageValue() < 300, "the ingot must repair the piece");
                return repaired;
            });
            each(helper, player, ticked, "modifier" + when, piece -> fireProtected(helper, player, piece));
            each(helper, player, ticked, "modifier removed" + when, piece -> {
                ItemStack stripped = Worktable.resolve(helper.getLevel().registryAccess(), fireProtected(helper, player, piece),
                        List.of(new ItemStack(Items.WET_SPONGE), ItemStack.EMPTY), 0).output();
                helper.assertTrue(!stripped.isEmpty() && ForgeweaveModifiers.of(stripped).isEmpty(),
                        "the worktable must take fire protection off, got " + stripped);
                return stripped;
            });
            // No station embosses armor, so the piece gets what an embossment writes on a stack.
            each(helper, player, ticked, "embossing" + when, piece -> {
                List<Identifier> traits = new ArrayList<>(piece.get(ForgeweaveDataComponents.TRAITS.get()));
                traits.add(id("magnetic2"));
                piece.set(ForgeweaveDataComponents.TRAITS.get(), traits);
                piece.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(Embossing.idFor(id("iron")), 1)));
                tick(helper, player, piece);
                helper.assertTrue(Embossing.on(piece) != null
                        && piece.get(ForgeweaveDataComponents.TRAITS.get()).contains(id("magnetic2")),
                        "the embossment and its trait must stay on the piece");
                return piece;
            });
            each(helper, player, ticked, "leveling" + when, piece -> {
                helper.assertTrue(ToolLeveling.addXp(piece, ToolLeveling.baseXp(piece), null), "the piece must level up");
                return piece;
            });
        }
        helper.succeed();
    }

    private static void each(GameTestHelper helper, Player player, boolean ticked, String what, UnaryOperator<ItemStack> change) {
        ItemStack piece = oldPiece(helper, player);
        if (ticked) {
            tick(helper, player, piece);
        }
        ItemStack changed = change.apply(piece);
        tick(helper, player, changed);
        assertStats(helper, BEFORE, BONUS, changed, what);
        tick(helper, player, changed);
        assertStats(helper, BEFORE, BONUS, changed, what + ", a second tick");
    }

    private static ItemStack fireProtected(GameTestHelper helper, Player player, ItemStack piece) {
        return take(helper, player, piece, new ItemStack(ForgeweaveItems.SEARED_BRICK.get(), 5));
    }

    /** A broken old piece gives nothing until it is repaired, and then has its old numbers. */
    @GameTest(template = "empty")
    public static void aBrokenOldPieceStaysBrokenUntilRepaired(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack piece = oldPiece(helper, player);
        piece.set(DataComponents.DAMAGE, piece.getMaxDamage() - 1);
        piece.set(ForgeweaveDataComponents.BROKEN.get(), true);
        tick(helper, player, piece);
        assertStats(helper, BEFORE, BONUS, piece, "broken");
        helper.assertTrue(ToolItem.isBroken(piece) && piece.getDamageValue() == piece.getMaxDamage() - 1,
                "the piece must stay broken, damage " + piece.getDamageValue());
        helper.assertTrue(piece.getAttributeModifiers().modifiers().isEmpty(),
                "a broken piece must give nothing, got " + piece.getAttributeModifiers().modifiers());
        ItemStack repaired = take(helper, player, piece, new ItemStack(Items.NETHERITE_INGOT));
        tick(helper, player, repaired);
        helper.assertFalse(ToolItem.isBroken(repaired), "the ingot must repair the piece");
        assertStats(helper, BEFORE, BONUS, repaired, "repaired");
        helper.succeed();
    }

    /** The number the swap warning shows is the bonus the piece has, or is about to get. */
    @GameTest(template = "empty")
    public static void theScreensKnowTheBonusBeforeTheFirstTick(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        ItemStack piece = oldPiece(helper, player);
        ArmorStats.Kept before = ToolAssemblyRecipes.keptBonus(registries, piece);
        helper.assertTrue(same(before.toughness(), BONUS.toughness()), "expected " + BONUS + " before the first tick, got " + before);
        tick(helper, player, piece);
        helper.assertTrue(before.equals(ToolAssemblyRecipes.keptBonus(registries, piece))
                && before.equals(stats(piece).kept().orElse(null)), "expected " + stats(piece).kept() + ", got " + before);
        ItemStack swapped = take(helper, player, piece, part(1, "iron"));
        helper.assertTrue(ArmorStats.Kept.NOTHING.equals(ToolAssemblyRecipes.keptBonus(registries, swapped)),
                "a swapped piece has nothing left to warn about");
        helper.succeed();
    }
}
