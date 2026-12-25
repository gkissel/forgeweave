package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * M4-3 (issue #678; SCOPE.md D14/D19/D23), moved onto its own block by issue #782 and back onto the
 * tool blocks by issue #1006, which retired that block: the light plate set assembles at the Tool
 * Station and the Tool Forge alike from plating + maille with the 1.20 clone's iron {@code
 * PlatingMaterialStats}, the wrong piece's plating is refused, damage taken wears and is attenuated
 * by the plating, a Broken piece stays on and protects nothing, and the station repairs it with the
 * plating's repair item.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ArmorGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    /** Iron plating: the 1.20 clone's durability rows, and vanilla iron's armor points since the armor buff. */
    private static final int[][] IRON = {{165, 2}, {240, 6}, {225, 5}, {195, 2}};

    private static ItemStack piece(GameTestHelper helper, Player player, Block station, ToolConstants.Entry entry) {
        return ToolAssembly.assembleAt(helper, player, STATION, station, ToolAssembly.entryOf(entry),
                List.of("iron", "iron"));
    }

    private static void assertIronPiece(GameTestHelper helper, ItemStack piece, int index, String where) {
        ToolConstants.Entry entry = ToolConstants.ARMOR.get(index);
        helper.assertTrue(piece.getItem() instanceof ArmorPieceItem
                        && BuiltInRegistries.ITEM.getKey(piece.getItem()).getPath().equals(entry.id()),
                where + " must assemble a " + entry.id() + ", got " + piece);
        ArmorStats stats = ArmorPieceItem.stats(piece);
        helper.assertTrue(stats != null, "an assembled piece carries ARMOR_STATS");
        helper.assertTrue(stats.durability() == IRON[index][0] && stats.armor() == IRON[index][1]
                        && stats.toughness() == 0 && stats.knockbackResistance() == 0,
                entry.id() + " must carry iron's " + IRON[index][0] + "/" + IRON[index][1] + ", got " + stats);
        helper.assertTrue(piece.getMaxDamage() == IRON[index][0],
                "max_damage is the plating's durability, got " + piece.getMaxDamage());
        helper.assertTrue(piece.get(ForgeweaveDataComponents.TOOL_STATS.get()) == null,
                "armor never carries tool_stats (D14)");
        helper.assertTrue(piece.getOrDefault(ForgeweaveDataComponents.ENCHANTABILITY.get(), 0) == 14,
                "enchantability is iron's 14 (D20)");
    }

    @GameTest(template = "empty")
    public static void everyPieceAssemblesAtTheToolStationWithIronValues(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (int i = 0; i < 4; i++) {
            assertIronPiece(helper, piece(helper, player, ForgeweaveBlocks.TOOL_STATION.get(), ToolConstants.ARMOR.get(i)),
                    i, "the Tool Station");
        }
        helper.succeed();
    }

    /**
     * Issue #1006: the light set builds at both tool blocks, so the Tool Forge assembles every one
     * of the four as well. Loaded straight into the container rather than through a build tab, so
     * this is {@code ToolAssemblyRecipes#resolveAssembly}'s own answer and not the sidebar's.
     */
    @GameTest(template = "empty")
    public static void everyLightPieceAlsoAssemblesAtTheToolForge(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (int i = 0; i < 4; i++) {
            assertIronPiece(helper, piece(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), ToolConstants.ARMOR.get(i)),
                    i, "the Tool Forge");
        }
        helper.succeed();
    }

    /**
     * Issue #1081: one Armor button for the whole light set, at the Tool Station and at the Tool
     * Forge alike. Its plating slot takes all four platings, and the one that goes in is what decides
     * the piece -- upstream 1.20's single {@code plate_armor} station layout, whose plating slot
     * carries exactly that four-item filter.
     */
    @GameTest(template = "empty")
    public static void theOneArmorTabBuildsEveryPieceFromItsPlating(GameTestHelper helper) {
        for (Block station : List.of(ForgeweaveBlocks.TOOL_STATION.get(), ForgeweaveBlocks.TOOL_FORGE.get())) {
            buildsEveryPieceFromItsPlating(helper, station, ForgeweaveItems.ARMOR_HELMET.get(),
                    ToolConstants.ARMOR, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /**
     * The same for the heavy set's own button, which only the Tool Forge offers (issue #1006's
     * {@code #forgeweave:large_tools} gate). Its third slot holds the large plate that makes the
     * piece heavy, and the plating still decides which piece.
     */
    @GameTest(template = "empty")
    public static void theOneHeavyArmorTabBuildsEveryPieceFromItsPlating(GameTestHelper helper) {
        buildsEveryPieceFromItsPlating(helper, ForgeweaveBlocks.TOOL_FORGE.get(),
                ForgeweaveItems.ARMOR_HEAVY_HELMET.get(), ToolConstants.HEAVY_ARMOR,
                ToolAssembly.part(ForgeweaveItems.PART_LARGE_PLATE.get(), "iron"));
        helper.succeed();
    }

    /**
     * Selects the one tab that builds {@code anyPiece}, then walks the whole set through it: each
     * piece's plating has to be accepted by the shared first slot and has to come out as that piece.
     *
     * @param extra what the tab's third slot takes, or empty when it has none
     */
    private static void buildsEveryPieceFromItsPlating(GameTestHelper helper, Block station,
            Item anyPiece, List<ToolConstants.Entry> set, ItemStack extra) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.setBlock(STATION, station);
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);

        int tab = ToolStationTabs.indexOfTool(anyPiece);
        helper.assertTrue(tab >= 0 && menu.clickMenuButton(player, tab),
                "the armor tab must exist and be selectable at " + station);
        helper.assertTrue(menu.getSlot(1).mayPlace(ToolAssembly.part(ForgeweaveItems.PART_MAILLE.get(), "iron")),
                "the armor tab takes maille in its second slot");

        for (ToolConstants.Entry constants : set) {
            // Slot 0 of every armor entry is its plating (ToolConstants#armor/#heavyArmor).
            ItemStack plating = ToolAssembly.part(ToolAssembly.entryOf(constants).part(0), "iron");
            helper.assertTrue(menu.getSlot(0).mayPlace(plating),
                    "the one armor tab must take " + constants.id() + "'s plating");

            blockEntity.container().setItem(0, plating);
            blockEntity.container().setItem(1, ToolAssembly.part(ForgeweaveItems.PART_MAILLE.get(), "iron"));
            blockEntity.container().setItem(2, extra.copy());
            menu.broadcastChanges();
            ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(output.getItem()).getPath().equals(constants.id()),
                    constants.id() + "'s plating must build a " + constants.id() + ", got " + output);
        }
    }

    /**
     * A survival mock player wearing a freshly assembled iron piece, ticked once so
     * {@code LivingEntity#detectEquipmentUpdates} has applied the piece's attribute modifiers -- a
     * mock player is not in the level's tick list, and a mock <em>server</em> player carries 60
     * ticks of spawn invulnerability that nothing here would ever count down.
     */
    private static Player wearing(GameTestHelper helper, ToolConstants.Entry entry) {
        Player player = GameTestCompat.inAir(helper.makeMockPlayer(GameType.SURVIVAL));
        player.setItemSlot(EquipmentSlot.CHEST, piece(helper, player, ForgeweaveBlocks.TOOL_STATION.get(), entry));
        player.tick();
        return player;
    }

    /**
     * A blow armor is allowed to stop: an ownerless explosion. Vanilla's {@code generic} sits in
     * {@code #minecraft:bypasses_armor}, and a mob attack scales with the difficulty setting.
     */
    private static DamageSource blow(GameTestHelper helper) {
        return helper.getLevel().damageSources().explosion(null, null);
    }

    /** Vanilla {@code CombatRules#getDamageAfterAbsorb}: 4 damage against 6 armor, 0 toughness. */
    private static final float BLOW = 4.0F;
    private static final float ABSORBED_BLOW = BLOW * (1.0F - Math.max(6.0F - BLOW / 2.0F, 6.0F * 0.2F) / 25.0F);

    @GameTest(template = "empty")
    public static void damageWearsThePlatingAndIsAttenuatedByItsArmor(GameTestHelper helper) {
        Player player = wearing(helper, ToolConstants.CHESTPLATE);
        DamageSource source = blow(helper);

        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(player.getArmorValue() == 6,
                            "an iron chestplate must give 6 armor, got " + player.getArmorValue());
                    float before = player.getHealth();
                    player.hurt(source, BLOW);
                    float lost = before - player.getHealth();
                    helper.assertTrue(Math.abs(lost - ABSORBED_BLOW) < 0.01F,
                            "expected the blow attenuated to " + ABSORBED_BLOW + ", lost " + lost);
                    ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
                    helper.assertTrue(worn.getDamageValue() == 1,
                            "the plating must take max(1, 4/4) durability, got " + worn.getDamageValue());
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void aBrokenPieceStaysEquippedAndProtectsNothing(GameTestHelper helper) {
        Player player = wearing(helper, ToolConstants.CHESTPLATE);
        ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
        // Wear it down through the real path: the clamp stops at max - 1 and raises BROKEN.
        chestplate.hurtAndBreak(chestplate.getMaxDamage() + 50, player, EquipmentSlot.CHEST);
        helper.assertTrue(ToolItem.isBroken(chestplate) && chestplate.getDamageValue() == chestplate.getMaxDamage() - 1,
                "wearing past its durability must leave the piece Broken, not destroyed: " + chestplate);
        player.tick(); // re-collects the equipment: the Broken piece's modifiers come off
        DamageSource source = blow(helper);

        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(player.getArmorValue() == 0,
                            "a Broken piece contributes no armor, got " + player.getArmorValue());
                    float before = player.getHealth();
                    player.hurt(source, BLOW);
                    helper.assertTrue(Math.abs(before - player.getHealth() - BLOW) < 0.01F,
                            "a Broken piece must not attenuate the blow, " + before + " became " + player.getHealth());
                    ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
                    helper.assertTrue(worn.is(ForgeweaveItems.ARMOR_CHESTPLATE.get()) && ToolItem.isBroken(worn),
                            "the Broken piece must stay equipped, got " + worn);
                    helper.assertTrue(worn.getDamageValue() == worn.getMaxDamage() - 1,
                            "a Broken piece takes no further durability damage");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void theStationRepairsAPieceWithThePlatingsRepairItem(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack chestplate = piece(helper, player, ForgeweaveBlocks.TOOL_STATION.get(), ToolConstants.CHESTPLATE);
        chestplate.set(DataComponents.DAMAGE, chestplate.getMaxDamage() - 1);
        chestplate.set(ForgeweaveDataComponents.BROKEN.get(), true);

        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        blockEntity.container().setItem(0, chestplate);
        blockEntity.container().setItem(1, new ItemStack(Items.IRON_INGOT, 1));
        for (int i = 2; i < ToolStationMenu.INPUT_SLOTS; i++) {
            blockEntity.container().setItem(i, ItemStack.EMPTY);
        }
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);
        helper.assertTrue(menu.getSlot(ToolStationMenu.HEAD_SLOT).mayPlace(chestplate),
                "the repair tab's head slot must take an armor piece");
        helper.assertTrue(menu.getSlot(1).mayPlace(new ItemStack(Items.IRON_INGOT)),
                "an iron-plated piece repairs with iron (D19)");
        helper.assertFalse(menu.getSlot(1).mayPlace(new ItemStack(Items.DIRT)), "dirt repairs nothing");
        menu.broadcastChanges();

        ItemStack repaired = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
        helper.assertTrue(repaired.is(ForgeweaveItems.ARMOR_CHESTPLATE.get()), "expected the repaired piece, got " + repaired);
        // One iron ingot is worth the plating's own 240 durability -- a full restore on a fresh piece.
        helper.assertTrue(repaired.getDamageValue() == 0, "one ingot restores the piece, damage left " + repaired.getDamageValue());
        helper.assertFalse(ToolItem.isBroken(repaired), "a repaired piece is no longer Broken");
        helper.succeed();
    }

    /**
     * Playtest checklist 1.0.0, line 31: repair, modify and rename all go through the one repair
     * tab, for all eight pieces. Each piece is built from iron at the block that builds it (the Tool
     * Station for the light set, the Tool Forge for the heavy set), worn to half its durability,
     * then taken through three station results in a row. One iron ingot has to give durability
     * back, 5 seared bricks have to land fire protection at 5 units, and a typed name has to come
     * out on the piece with the modifier still on it. The existing tests cover the chestplates only.
     */
    @GameTest(template = "empty")
    public static void everyPieceRepairsModifiesAndRenamesAtItsStation(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Identifier fireProtection = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "fire_protection");
        for (ToolConstants.Entry entry : allPieces()) {
            boolean heavy = ToolConstants.HEAVY_ARMOR.contains(entry);
            Block station = heavy ? ForgeweaveBlocks.TOOL_FORGE.get() : ForgeweaveBlocks.TOOL_STATION.get();
            ItemStack built = ToolAssembly.assembleAt(helper, player, STATION, station, ToolAssembly.entryOf(entry),
                    heavy ? List.of("iron", "iron", "iron") : List.of("iron", "iron"));
            Item kind = built.getItem();
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(kind).getPath().equals(entry.id()),
                    "the fixture must be a " + entry.id() + ", got " + built);
            int damage = built.getMaxDamage() / 2;
            built.set(DataComponents.DAMAGE, damage);

            ItemStack repaired = take(helper, load(helper, player, built, new ItemStack(Items.IRON_INGOT)), player);
            helper.assertTrue(repaired.is(kind) && repaired.getDamageValue() < damage,
                    entry.id() + ": one iron ingot must repair it below " + damage + ", got " + repaired.getDamageValue());

            ItemStack modified = take(helper, load(helper, player, repaired,
                    new ItemStack(ForgeweaveItems.SEARED_BRICK.get(), 5)), player);
            ModifierEntry fire = ForgeweaveModifiers.entry(modified, fireProtection);
            helper.assertTrue(modified.is(kind) && fire != null && fire.level() == 5,
                    entry.id() + ": 5 seared bricks must apply fire protection at 5 units, got " + fire);

            ToolStationMenu menu = load(helper, player, modified, ItemStack.EMPTY);
            menu.setToolName("Aegis");
            ItemStack renamed = take(helper, menu, player);
            Component name = renamed.get(DataComponents.CUSTOM_NAME);
            helper.assertTrue(renamed.is(kind) && name != null && "Aegis".equals(name.getString()),
                    entry.id() + ": the typed name must land on the piece, got " + name);
            helper.assertTrue(fire.equals(ForgeweaveModifiers.entry(renamed, fireProtection)),
                    entry.id() + ": a rename must keep the modifier");
        }
        helper.succeed();
    }

    private static List<ToolConstants.Entry> allPieces() {
        return Stream.concat(ToolConstants.ARMOR.stream(), ToolConstants.HEAVY_ARMOR.stream()).toList();
    }

    /** The block at {@link #STATION} loaded with {@code piece} in the head slot and {@code reagent} next to it. */
    private static ToolStationMenu load(GameTestHelper helper, Player player, ItemStack piece, ItemStack reagent) {
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(0, piece);
        blockEntity.container().setItem(1, reagent);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);
        menu.broadcastChanges();
        return menu;
    }

    private static ItemStack take(GameTestHelper helper, ToolStationMenu menu, Player player) {
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        helper.assertFalse(output.isEmpty(), "expected the station to produce a result"
                + (menu.rejection() == null ? "" : "; it says: " + menu.rejection().message().getString()));
        menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, output);
        return output;
    }
}
