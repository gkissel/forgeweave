package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.Embossing;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * Issue #735 (epic #730, slice 1), moved onto the Armor Station by issue #782 and onto the Tool
 * Forge alone by issue #1006, which retired that block and put the four pieces in {@code
 * #forgeweave:large_tools}: the
 * heavy set assembles from plating + maille + large plate with armor x1.4 off the plating's block
 * (toughness/knockback resistance/durability unchanged), each worn piece slows the wearer in
 * proportion to the armor it adds (the four stack multiplicatively), and a row without its large plate is the plain piece,
 * never the heavy one.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class HeavyArmorGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    /** Iron's plating rows (the 1.20 clone's {@code MaterialStatsDataProvider}): durability as-is, armor x1.4. */
    private static final int[] IRON_DURABILITY = {165, 240, 225, 195};
    private static final float[] IRON_HEAVY_ARMOR = {2.8F, 8.4F, 7.0F, 2.8F};
    /** Share of full speed left with that piece alone, helmet to boots. */
    private static final double[] SPEED = {0.97, 0.92, 0.94, 0.97};

    private static ItemStack piece(GameTestHelper helper, Player player, Block station, ToolConstants.Entry entry) {
        return ToolAssembly.assembleAt(helper, player, STATION, station, ToolAssembly.entryOf(entry),
                List.of("iron", "iron", "iron"));
    }

    private static void assertIronPiece(GameTestHelper helper, ItemStack piece, int index, String where) {
        ToolConstants.Entry entry = ToolConstants.HEAVY_ARMOR.get(index);
        helper.assertTrue(piece.getItem() instanceof ArmorPieceItem
                        && BuiltInRegistries.ITEM.getKey(piece.getItem()).getPath().equals(entry.id()),
                where + " must assemble a " + entry.id() + ", got " + piece);
        ArmorStats stats = ArmorPieceItem.stats(piece);
        helper.assertTrue(stats != null, "an assembled heavy piece carries ARMOR_STATS");
        helper.assertTrue(stats.durability() == IRON_DURABILITY[index]
                        && Math.abs(stats.armor() - IRON_HEAVY_ARMOR[index]) < 1e-4F
                        && stats.toughness() == 0 && stats.knockbackResistance() == 0,
                entry.id() + " must carry iron's " + IRON_DURABILITY[index] + "/" + IRON_HEAVY_ARMOR[index]
                        + ", got " + stats);
        helper.assertTrue(piece.getMaxDamage() == IRON_DURABILITY[index],
                "max_damage is the plating's durability, unchanged by the large plate");
        helper.assertTrue(piece.getOrDefault(ForgeweaveDataComponents.ENCHANTABILITY.get(), 0) == 14,
                "enchantability is iron's 14 (D20)");
    }

    @GameTest(template = "empty")
    public static void everyHeavyPieceAssemblesAtTheToolForgeWithIronValues(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (int i = 0; i < 4; i++) {
            assertIronPiece(helper, piece(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(),
                    ToolConstants.HEAVY_ARMOR.get(i)), i, "the Tool Forge");
        }
        helper.succeed();
    }

    /**
     * Issue #1006: the heavy set is in {@code #forgeweave:large_tools}, so a plain Tool Station
     * refuses it the way it refuses a hammer, and the Tool Forge is the only place it builds.
     * Loaded straight into the container, so this is the assembly resolver's own answer rather than
     * the sidebar merely not offering the tab.
     */
    @GameTest(template = "empty")
    public static void theToolStationRefusesHeavyArmorButTheForgeTakesIt(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack refused = piece(helper, player, ForgeweaveBlocks.TOOL_STATION.get(), ToolConstants.HEAVY_CHESTPLATE);
        helper.assertTrue(refused.isEmpty(),
                "the Tool Station must refuse to assemble heavy armor, got " + refused);

        ItemStack built = piece(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), ToolConstants.HEAVY_CHESTPLATE);
        helper.assertTrue(built.is(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE.get()),
                "the Tool Forge must assemble it, got " + built);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void withoutItsLargePlateTheRowBuildsThePlainPiece(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(STATION, ForgeweaveBlocks.TOOL_FORGE.get());
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);
        blockEntity.container().setItem(0, ToolAssembly.part(ForgeweaveItems.PART_PLATING_CHESTPLATE.get(), "iron"));
        blockEntity.container().setItem(1, ToolAssembly.part(ForgeweaveItems.PART_MAILLE.get(), "iron"));
        blockEntity.container().setItem(2, ItemStack.EMPTY);
        menu.broadcastChanges();
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue(output.is(ForgeweaveItems.ARMOR_CHESTPLATE.get()),
                "plating + maille alone is the plain chestplate, never the heavy one; got " + output);

        blockEntity.container().setItem(2, ToolAssembly.part(ForgeweaveItems.PART_LARGE_PLATE.get(), "iron"));
        menu.broadcastChanges();
        output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue(output.is(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE.get()),
                "plating + maille + large plate is the heavy chestplate, got " + output);
        helper.succeed();
    }

    /**
     * Issue #1349: the large plate is a tool part, but in armor its material gives its armor trait.
     * Amethyst bronze's Crumbling only speeds up digging, so it has no place on a chestplate.
     */
    @GameTest(template = "empty")
    public static void theLargePlateGivesItsMaterialsArmorTrait(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (ToolConstants.Entry entry : ToolConstants.HEAVY_ARMOR) {
            ItemStack piece = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                    ToolAssembly.entryOf(entry), List.of("cobalt", "iron", "amethyst_bronze"));
            List<String> traits = piece.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.<ResourceLocation>of())
                    .stream().map(ResourceLocation::getPath).toList();
            helper.assertTrue(traits.contains("crystalstrike") && !traits.contains("crumbling"),
                    entry.id() + " with an amethyst bronze plate must have crystalstrike and not crumbling, got " + traits);
        }
        helper.succeed();
    }

    /**
     * A chestplate saved before issue #1349 holds the plate's tool trait. The first tick swaps it for
     * the armor trait and keeps the damage, and an embossment's copy of that same trait stays.
     */
    @GameTest(template = "empty")
    public static void anOldHeavyPieceSwapsItsPlateTraitOnce(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack current = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                ToolAssembly.entryOf(ToolConstants.HEAVY_CHESTPLATE), List.of("cobalt", "iron", "amethyst_bronze"));
        List<ResourceLocation> now = current.get(ForgeweaveDataComponents.TRAITS.get());
        ResourceLocation crumbling = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "crumbling");
        ResourceLocation crystalstrike = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "crystalstrike");

        ItemStack old = current.copy();
        old.set(ForgeweaveDataComponents.TRAITS.get(),
                now.stream().map(trait -> trait.equals(crystalstrike) ? crumbling : trait).toList());
        old.set(DataComponents.DAMAGE, 7);
        ItemStack embossed = old.copy();
        embossed.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(
                Embossing.idFor(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "amethyst_bronze")), 1)));

        old.inventoryTick(helper.getLevel(), player, 0, false);
        helper.assertTrue(now.equals(old.get(ForgeweaveDataComponents.TRAITS.get())),
                "an old piece must end up with today's traits " + now + ", got " + old.get(ForgeweaveDataComponents.TRAITS.get()));
        helper.assertValueEqual(old.getDamageValue(), 7, "damage after the swap");

        embossed.inventoryTick(helper.getLevel(), player, 0, false);
        helper.assertTrue(embossed.get(ForgeweaveDataComponents.TRAITS.get()).contains(crumbling),
                "an amethyst bronze embossment must keep its Crumbling");
        helper.succeed();
    }

    /**
     * The four pieces add up to 21 armor, though their floats make 20.9999995 and vanilla rounds down. A
     * piece from an old world holds the same floats in a block without {@code kept} and gives the same. The
     * blow checks the damage too: 10 damage against 21 armor lets 3.6 through, against 20 armor 4.
     */
    @GameTest(template = "empty")
    public static void aFullHeavyIronSetGivesTwentyOneArmor(GameTestHelper helper) {
        for (boolean old : new boolean[] {false, true}) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            for (int i = 0; i < 4; i++) {
                ItemStack stack = piece(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), ToolConstants.HEAVY_ARMOR.get(i));
                if (old) {
                    stack.set(ForgeweaveDataComponents.ARMOR_STATS.get(),
                            new ArmorStats(IRON_HEAVY_ARMOR[i], 0.0F, 0.0F, IRON_DURABILITY[i]));
                }
                player.setItemSlot(((ArmorPieceItem) stack.getItem()).getEquipmentSlot(), stack);
            }
            player.tick();
            String set = old ? "an old heavy iron set" : "a heavy iron set";
            helper.assertTrue(player.getArmorValue() == 21, set + " must give 21 armor, got " + player.getArmorValue()
                    + " from " + player.getAttributeValue(Attributes.ARMOR));
            float lost = TraitPairingGameTests.lost(player, helper.getLevel().damageSources().cactus(), 10.0F);
            helper.assertTrue(Math.abs(lost - 3.6F) < 1e-3F, set + " must let 3.6 of 10 damage through, got " + lost);
        }
        helper.succeed();
    }

    /** Movement speed over its base after wearing {@code entries}, ticked once so the worn modifiers apply. */
    private static double speedWearing(GameTestHelper helper, List<ToolConstants.Entry> entries) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (ToolConstants.Entry entry : entries) {
            ItemStack stack = piece(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), entry);
            player.setItemSlot(((ArmorPieceItem) stack.getItem()).getEquipmentSlot(), stack);
        }
        player.tick();
        return player.getAttributeValue(Attributes.MOVEMENT_SPEED)
                / player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
    }

    @GameTest(template = "empty")
    public static void eachHeavyPieceSlowsByItsShareOfTheSet(GameTestHelper helper) {
        for (int i = 0; i < SPEED.length; i++) {
            ToolConstants.Entry entry = ToolConstants.HEAVY_ARMOR.get(i);
            double ratio = speedWearing(helper, List.of(entry));
            helper.assertTrue(Math.abs(ratio - SPEED[i]) < 1e-6,
                    entry.id() + " must give " + SPEED[i] + " of full speed, got " + ratio);
        }
        helper.assertTrue(Math.abs(speedWearing(helper, List.of()) - 1.0) < 1e-6,
                "an unarmored player keeps full speed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theFullHeavySetStacksMultiplicatively(GameTestHelper helper) {
        double ratio = speedWearing(helper, ToolConstants.HEAVY_ARMOR);
        // Four ADD_MULTIPLIED_TOTAL modifiers compound (#730: "about -20%").
        double expected = SPEED[0] * SPEED[1] * SPEED[2] * SPEED[3];
        helper.assertTrue(Math.abs(ratio - expected) < 1e-6, "the set must give " + expected + " speed, got " + ratio);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aPlainPieceLeavesMovementSpeedAlone(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                ToolAssembly.entryOf(ToolConstants.CHESTPLATE), List.of("iron", "iron"));
        player.setItemSlot(EquipmentSlot.CHEST, stack);
        player.tick();
        double ratio = player.getAttributeValue(Attributes.MOVEMENT_SPEED)
                / player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(Math.abs(ratio - 1.0) < 1e-6, "a plate chestplate must not slow the wearer, got " + ratio);
        helper.succeed();
    }
}
