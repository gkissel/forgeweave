package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.common.ModConfigSpec;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CraftingStationBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.menu.CraftingStationMenu;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.recipe.GearConversion;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * A plain tool, weapon or armor piece alone in a crafting grid: what it becomes, what comes along, that its
 * parts stay with it, and that nothing with more on it than its material converts.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class GearConversionGameTests {

    /** One row of the table: what goes in, what comes out, and the materials of its parts in slot order. */
    private record Row(Item from, Item to, List<String> parts) {}

    /** The player behind each test's crafting table. */
    private static final Map<GameTestHelper, ServerPlayer> PLAYERS = new WeakHashMap<>();

    private static final Map<String, List<Item>> VANILLA_TOOLS = Map.of(
            "wood", List.of(Items.WOODEN_PICKAXE, Items.WOODEN_SHOVEL, Items.WOODEN_AXE, Items.WOODEN_HOE, Items.WOODEN_SWORD),
            "stone", List.of(Items.STONE_PICKAXE, Items.STONE_SHOVEL, Items.STONE_AXE, Items.STONE_HOE, Items.STONE_SWORD),
            "copper", List.of(Items.COPPER_PICKAXE, Items.COPPER_SHOVEL, Items.COPPER_AXE, Items.COPPER_HOE, Items.COPPER_SWORD),
            "iron", List.of(Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_AXE, Items.IRON_HOE, Items.IRON_SWORD),
            "diamond", List.of(Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_AXE, Items.DIAMOND_HOE, Items.DIAMOND_SWORD),
            "netherite", List.of(Items.NETHERITE_PICKAXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_AXE, Items.NETHERITE_HOE,
                    Items.NETHERITE_SWORD));

    private static final Map<String, Item> VANILLA_SPEARS = Map.of("wood", Items.WOODEN_SPEAR, "stone", Items.STONE_SPEAR,
            "copper", Items.COPPER_SPEAR, "iron", Items.IRON_SPEAR, "diamond", Items.DIAMOND_SPEAR, "netherite", Items.NETHERITE_SPEAR);

    private static final Map<String, List<Item>> VANILLA_ARMOR = Map.of(
            "copper", List.of(Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS),
            "leather", List.of(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS),
            "iron", List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS),
            "diamond", List.of(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS),
            "netherite", List.of(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS));

    private static boolean isArmor(Item item) {
        return VANILLA_ARMOR.values().stream().anyMatch(armor -> armor.contains(item));
    }

    private static List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        VANILLA_TOOLS.forEach((material, tools) -> {
            rows.add(new Row(tools.get(0), ForgeweaveItems.TOOL_PICKAXE.get(), List.of(material, "wood", "wood")));
            rows.add(new Row(tools.get(1), ForgeweaveItems.TOOL_SHOVEL.get(), List.of(material, "wood", "wood")));
            rows.add(new Row(tools.get(2), ForgeweaveItems.TOOL_HATCHET.get(), List.of(material, "wood", "wood")));
            rows.add(new Row(tools.get(3), ForgeweaveItems.TOOL_MATTOCK.get(), List.of("wood", material, material)));
            rows.add(new Row(tools.get(4), ForgeweaveItems.TOOL_BROADSWORD.get(), List.of("wood", material, "wood")));
        });
        List<Item> pieces = List.of(ForgeweaveItems.ARMOR_HELMET.get(), ForgeweaveItems.ARMOR_CHESTPLATE.get(),
                ForgeweaveItems.ARMOR_LEGGINGS.get(), ForgeweaveItems.ARMOR_BOOTS.get());
        VANILLA_ARMOR.forEach((material, armor) -> {
            for (int piece = 0; piece < pieces.size(); piece++) {
                rows.add(new Row(armor.get(piece), pieces.get(piece), List.of(material, "wood")));
            }
        });
        VANILLA_SPEARS.forEach((material, spear) ->
                rows.add(new Row(spear, ForgeweaveItems.TOOL_SPEAR.get(), List.of("wood", material, "wood"))));
        rows.add(new Row(Items.SHIELD, ForgeweaveItems.TOOL_SHIELD.get(), List.of("wood", "wood", "wood")));
        return rows;
    }

    // ------------------------------------------------------------------------------- the table

    @GameTest(template = "empty")
    public static void everyPlainToolBecomesOursWithAHeadOfItsMaterial(GameTestHelper helper) {
        assertRows(helper, rows().stream().filter(row -> !isArmor(row.from())).toList(), 6 * 5 + 6 + 1);
    }

    @GameTest(template = "empty")
    public static void everyPlainArmorPieceBecomesOursWithAPlatingOfItsMaterial(GameTestHelper helper) {
        assertRows(helper, rows().stream().filter(row -> isArmor(row.from())).toList(), 5 * 4);
    }

    private static void assertRows(GameTestHelper helper, List<Row> rows, int count) {
        helper.assertValueEqual(rows.size(), count, "rows");
        for (Row row : rows) {
            ItemStack made = craft(helper, new ItemStack(row.from()));
            helper.assertTrue(made.is(row.to()), row.from() + " must become " + row.to() + ", got " + made);
            helper.assertValueEqual(materials(made), row.parts(), "parts of a converted " + row.from());
            ItemStack built = ToolAssemblyRecipes.assemble(registries(helper), ToolAssemblyRecipes.entryFor(made).orElseThrow(),
                    row.parts().stream().map(GearConversionGameTests::id).toList()).orElseThrow();
            ItemStack unmarked = made.copy();
            unmarked.remove(ForgeweaveDataComponents.CONVERTED_PARTS.get());
            unmarked.remove(DataComponents.DAMAGE_RESISTANT); // See netheriteStaysFireResistant.
            helper.assertTrue(ItemStack.matches(unmarked, built),
                    "a converted " + row.from() + " must be what a station builds of the same parts, got "
                            + unmarked.getComponentsPatch() + " and not " + built.getComponentsPatch());
        }
        helper.succeed();
    }

    /** Gold and scute are no material here, chain is no plate, a wooden shortbow wears out in 35 shots, and the rest has no equal or needs the Tool Forge. */
    @GameTest(template = "empty")
    public static void whatHasNoEqualStaysWhatItIs(GameTestHelper helper) {
        List<Item> stay = List.of(Items.GOLDEN_PICKAXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_AXE, Items.GOLDEN_HOE, Items.GOLDEN_SWORD, Items.GOLDEN_SPEAR,
                Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS,
                Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS,
                Items.TURTLE_HELMET, Items.ELYTRA, Items.WOLF_ARMOR, Items.IRON_HORSE_ARMOR, Items.BOW, Items.CROSSBOW, Items.MACE, Items.TRIDENT,
                Items.SHEARS, Items.FISHING_ROD, Items.FLINT_AND_STEEL, Items.BRUSH, Items.CARROT_ON_A_STICK, Items.STICK);
        stay.forEach(item -> assertStays(helper, new ItemStack(item), item + ""));
        // What came out does not go in again.
        rows().forEach(row -> assertStays(helper, craft(helper, new ItemStack(row.from())), "a converted " + row.from()));
        // The list above and the table are together all the gear vanilla has, so a port with more of it fails here.
        Set<Item> known = Stream.concat(stay.stream(), rows().stream().map(Row::from)).collect(Collectors.toCollection(HashSet::new));
        known.addAll(List.of(Items.WARPED_FUNGUS_ON_A_STICK));
        List<Item> unknown = BuiltInRegistries.ITEM.stream().filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft"))
                .filter(item -> new ItemStack(item).isDamageableItem() && !known.contains(item)).toList();
        helper.assertTrue(unknown.isEmpty(), "vanilla gear nobody decided on: " + unknown);
        helper.succeed();
    }

    // --------------------------------------------------------------------------------- the grid

    @GameTest(template = "empty")
    public static void theCraftingTableTakesOneAndLeavesNothingBehind(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, Blocks.CRAFTING_TABLE);
        ServerPlayer player = helper.makeMockServerPlayerInLevel(); // The table shows a result to nobody else.
        CraftingMenu menu = table(helper, player);
        menu.getSlot(5).set(new ItemStack(Items.STONE_PICKAXE));
        helper.assertTrue(menu.getSlot(0).getItem().is(ForgeweaveItems.TOOL_PICKAXE.get()), "the table must show the result");
        menu.getSlot(6).set(new ItemStack(Items.STICK));
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "a tool that is not alone must not convert");
        menu.getSlot(6).set(ItemStack.EMPTY);
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertTrue(menu.slots.subList(0, 10).stream().noneMatch(slot -> slot.hasItem()), "the grid must be empty after the craft");
        helper.assertValueEqual(player.getInventory().countItem(ForgeweaveItems.TOOL_PICKAXE.get()), 1, "pickaxes made");
        helper.assertValueEqual(player.getInventory().countItem(Items.STONE_PICKAXE), 0, "stone pickaxes left");
        helper.succeed();
    }

    /** Two worn tools are vanilla's repair, before and after this. */
    @GameTest(template = "empty")
    public static void twoWornToolsStillRepairEachOther(GameTestHelper helper) {
        ItemStack worn = damaged(Items.IRON_PICKAXE, 200);
        ItemStack made = craft(helper, worn, worn.copy());
        helper.assertTrue(made.is(Items.IRON_PICKAXE), "two iron pickaxes must give an iron pickaxe, got " + made);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theCraftingStationConvertsToo(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ForgeweaveBlocks.CRAFTING_STATION.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        CraftingStationBlockEntity station = helper.getBlockEntity(pos, CraftingStationBlockEntity.class);
        CraftingStationMenu menu = new CraftingStationMenu(1, player.getInventory(), station.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(pos)), null);
        player.containerMenu = menu;
        menu.getSlot(4).set(enchantedSword(helper)); // With something to lose, so the station has to know the player.
        menu.broadcastChanges();
        menu.clicked(CraftingStationMenu.OUTPUT_SLOT, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertValueEqual(player.getInventory().countItem(ForgeweaveItems.TOOL_BROADSWORD.get()), 1, "broadswords made");
        helper.assertTrue(menu.getSlot(4).getItem().isEmpty(), "the sword must be spent");
        helper.succeed();
    }

    /** A Crafter converts what loses nothing. The rest it leaves alone, even while somebody has its screen open. */
    @GameTest(template = "empty")
    public static void theCrafterConvertsOnlyWhatLosesNothing(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, Blocks.CRAFTER);
        CrafterBlockEntity crafter = helper.getBlockEntity(pos, CrafterBlockEntity.class);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        for (boolean open : new boolean[] {false, true}) {
            player.containerMenu = open ? crafter.createMenu(1, player.getInventory(), player) : player.inventoryMenu;
            helper.assertTrue(crafted(helper, crafter, new ItemStack(Items.IRON_CHESTPLATE)).is(ForgeweaveItems.ARMOR_CHESTPLATE.get()),
                    "a crafter must convert an iron chestplate");
            for (ItemStack loses : List.of(enchantedSword(helper), new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.STONE_HOE),
                    new ItemStack(Items.SHIELD))) {
                helper.assertFalse(warnings(helper, loses).isEmpty(), loses + " must have a warning");
                ItemStack made = crafted(helper, crafter, loses);
                helper.assertTrue(made.isEmpty(), "a crafter must leave " + loses + " alone, got " + made);
            }
        }
        helper.succeed();
    }

    private static ItemStack crafted(GameTestHelper helper, CrafterBlockEntity crafter, ItemStack stack) {
        crafter.setItem(0, stack);
        CraftingInput input = crafter.asCraftInput();
        return CrafterBlock.getPotentialResults(helper.getLevel(), input)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    /** What a machine does that asks for a recipe without any player. */
    @GameTest(template = "empty")
    public static void withoutAPlayerNothingIsLost(GameTestHelper helper) {
        for (Row row : rows()) {
            ItemStack made = craftUnseen(helper, new ItemStack(row.from()));
            helper.assertValueEqual(made.isEmpty(), !warnings(helper, new ItemStack(row.from())).isEmpty(),
                    row.from() + " without a player gives nothing");
        }
        helper.assertTrue(craftUnseen(helper, enchantedSword(helper)).isEmpty(), "an enchanted sword must stay");
        helper.assertTrue(craftUnseen(helper, new ItemStack(Items.IRON_SWORD)).is(ForgeweaveItems.TOOL_BROADSWORD.get()), "a plain one converts");
        helper.succeed();
    }

    /**
     * A client hears of a changed option only when it joins again, so what the preview says comes from the two
     * items and not from the client's options.
     */
    @GameTest(template = "empty")
    public static void thePreviewAsksNoOption(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        CraftingMenu menu = table(helper, player);
        menu.getSlot(5).set(enchantedSword(helper)); // Made with allowVanillaEnchanting off.
        with(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING, true, () -> with(ForgeweaveConfig.GEAR_CONVERSION, false, () ->
                helper.assertValueEqual(GearConversion.preview(registries(helper), menu, menu.getSlot(0))
                                .map(lines -> lines.stream().map(Component::getString).toList()),
                        Optional.of(List.of("Will be lost: Sharpness III")), "warnings with other options than the server had")));
        with(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING, true, () -> menu.getSlot(5).set(enchantedSword(helper)));
        helper.assertValueEqual(GearConversion.preview(registries(helper), menu, menu.getSlot(0)), Optional.of(List.of()),
                "warnings for a sword that kept its enchantment");
        helper.succeed();
    }

    /** What a player carries is on the screen of a crafting table too, but nobody is about to craft with it. */
    @GameTest(template = "empty")
    public static void theInventoryIsNoGrid(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ItemStack carried = enchantedSword(helper);
        player.getInventory().setItem(3, carried);
        table(helper, player);
        helper.assertTrue(craftUnseen(helper, player.getInventory().getItem(3)).isEmpty(), "a carried sword must not convert elsewhere");
        helper.succeed();
    }

    /** A Crafter remembers that an item had this recipe. It still may not lose anything once an option changes. */
    @GameTest(template = "empty")
    public static void aCrafterThatRemembersLosesNothing(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, Blocks.CRAFTER);
        CrafterBlockEntity crafter = helper.getBlockEntity(pos, CrafterBlockEntity.class);
        with(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING, true, () -> helper.assertTrue(
                crafted(helper, crafter, enchantedSword(helper)).isEnchanted(), "with nothing to lose it converts"));
        ItemStack made = crafted(helper, crafter, enchantedSword(helper));
        helper.assertTrue(made.isEmpty(), "now it must not, got " + made);
        helper.succeed();
    }

    /** The preview finds the item behind a result slot in the vanilla table, and nothing behind a chest slot. */
    @GameTest(template = "empty")
    public static void thePreviewKnowsAResultSlot(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        CraftingMenu menu = table(helper, player);
        menu.getSlot(5).set(enchantedSword(helper));
        helper.assertValueEqual(GearConversion.preview(registries(helper), menu, menu.getSlot(0)).map(List::size),
                Optional.of(1), "warnings at the result slot");
        ItemStack made = menu.getSlot(0).getItem().copy();
        SimpleContainer container = new SimpleContainer(27);
        container.setItem(0, enchantedSword(helper));
        container.setItem(1, made);
        ChestMenu chest = ChestMenu.threeRows(2, player.getInventory(), container);
        helper.assertTrue(GearConversion.preview(registries(helper), chest, chest.getSlot(1)).isEmpty(), "a chest is no crafting grid");
        helper.succeed();
    }

    // --------------------------------------------------------------------------- what comes along

    /** The same share of the durability, rounded against the player, and never a Broken tool. */
    @GameTest(template = "empty")
    public static void wearKeepsItsShare(GameTestHelper helper) {
        for (Row row : rows()) {
            int max = new ItemStack(row.from()).getMaxDamage();
            for (int damage : new int[] {0, 1, max / 2, max - 1}) {
                ItemStack made = craft(helper, damaged(row.from(), damage));
                double before = (double) (max - damage) / max;
                double after = (double) (made.getMaxDamage() - made.getDamageValue()) / made.getMaxDamage();
                // The last use a worn item had stays a use: 2 points, because the last one is Broken.
                double floor = 2.0 / made.getMaxDamage();
                helper.assertTrue(after <= Math.max(before, floor) + 1.0E-9 && after >= before - 1.0 / made.getMaxDamage() - 1.0E-9,
                        row.from() + " at " + before + " came out at " + after);
                helper.assertFalse(ToolItem.isBroken(made) || made.getDamageValue() >= made.getMaxDamage() - 1,
                        row.from() + " with " + damage + " damage came out broken");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nameAnvilCostAndTrimComeAlong(GameTestHelper helper) {
        ItemStack plate = damaged(Items.DIAMOND_CHESTPLATE, 10);
        plate.set(DataComponents.CUSTOM_NAME, Component.literal("Fred"));
        plate.set(DataComponents.REPAIR_COST, 15);
        ArmorTrim trim = new ArmorTrim(
                registries(helper).lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD),
                registries(helper).lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SILENCE));
        plate.set(DataComponents.TRIM, trim);
        ItemStack made = craft(helper, plate);
        helper.assertValueEqual(made.getHoverName().getString(), "Fred", "name");
        helper.assertValueEqual(made.get(DataComponents.REPAIR_COST), 15, "anvil cost");
        helper.assertValueEqual(made.get(DataComponents.TRIM), trim, "trim");
        helper.assertValueEqual(warnings(helper, plate), List.of(), "warnings");
        helper.succeed();
    }

    /** Netherite's: fire and lava do not wear it. It goes with the head or the plating, and only with that. */
    @GameTest(template = "empty")
    public static void netheriteStaysFireResistant(GameTestHelper helper) {
        for (Row row : rows()) {
            boolean wanted = new ItemStack(row.from()).has(DataComponents.DAMAGE_RESISTANT);
            helper.assertValueEqual(wanted, row.parts().contains("netherite"), row.from() + " is fire resistant in vanilla");
            ItemStack made = craft(helper, new ItemStack(row.from()));
            helper.assertValueEqual(made.has(DataComponents.DAMAGE_RESISTANT), wanted, "fire resistance of a converted " + row.from());
            helper.assertValueEqual(made.canBeHurtBy(helper.getLevel().damageSources().lava()), !wanted, "lava wears a converted " + row.from());
        }
        ItemStack plate = craft(helper, new ItemStack(Items.NETHERITE_CHESTPLATE));
        helper.assertTrue(swap(helper, plate, ForgeweaveItems.PART_MAILLE.get()).output().has(DataComponents.DAMAGE_RESISTANT),
                "another maille must leave it");
        helper.assertFalse(swap(helper, plate, ForgeweaveItems.PART_PLATING_CHESTPLATE.get()).output().has(DataComponents.DAMAGE_RESISTANT),
                "another plating must take it away");
        helper.succeed();
    }

    /** Leather keeps doing what it does in vanilla: warm in any piece, and boots that stand on powder snow. */
    @GameTest(template = "empty")
    public static void leatherStaysWarmAndLightOnSnow(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(player.canFreeze(), "a bare player freezes");
        for (Item item : VANILLA_ARMOR.get("leather")) {
            ItemStack made = craft(helper, new ItemStack(item));
            EquipmentSlot slot = new ItemStack(item).get(DataComponents.EQUIPPABLE).slot();
            player.setItemSlot(slot, made);
            helper.assertFalse(player.canFreeze(), "a converted " + item + " must keep its wearer warm");
            helper.assertValueEqual(PowderSnowBlock.canEntityWalkOnPowderSnow(player), item == Items.LEATHER_BOOTS, "walking on snow in " + item);
            player.setItemSlot(slot, craft(helper, new ItemStack(VANILLA_ARMOR.get("iron").get(slotIndex(slot)))));
            helper.assertTrue(player.canFreeze() && !PowderSnowBlock.canEntityWalkOnPowderSnow(player), "iron does neither");
            player.setItemSlot(slot, ItemStack.EMPTY);
        }
        helper.assertValueEqual(warnings(helper, new ItemStack(foreign("lined_chestplate"))),
                List.of("Will be lost: Protection from freezing"), "warnings for another mod's warm chestplate");
        helper.succeed();
    }

    private static int slotIndex(EquipmentSlot slot) {
        return List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET).indexOf(slot);
    }

    /** What the stats alone do not say: half the durability, and a mattock that is no hoe on leaves. */
    @GameTest(template = "empty")
    public static void whatGetsWorseIsWarnedAbout(GameTestHelper helper) {
        String hoe = "Slower than a hoe on leaves and sculk";
        helper.assertValueEqual(warnings(helper, new ItemStack(Items.IRON_HOE)), List.of(hoe), "iron hoe");
        helper.assertValueEqual(warnings(helper, new ItemStack(Items.DIAMOND_HOE)), List.of("Durability falls from 1561 to 725", hoe), "diamond hoe");
        helper.assertValueEqual(warnings(helper, new ItemStack(Items.NETHERITE_PICKAXE)), List.of("Durability falls from 2031 to 1090"), "netherite pickaxe");
        helper.assertValueEqual(warnings(helper, new ItemStack(Items.IRON_PICKAXE)), List.of(), "iron pickaxe");
        for (BlockState block : List.of(Blocks.OAK_LEAVES.defaultBlockState(), Blocks.SCULK.defaultBlockState())) {
            helper.assertTrue(craft(helper, new ItemStack(Items.IRON_HOE)).getDestroySpeed(block)
                    < new ItemStack(Items.IRON_HOE).getDestroySpeed(block), "the mattock must be slower on " + block);
        }
        helper.succeed();
    }

    /** What our gear cannot show is named in the preview. */
    @GameTest(template = "empty")
    public static void dyeAndBannerAreWarnedAbout(GameTestHelper helper) {
        ItemStack tunic = new ItemStack(Items.LEATHER_CHESTPLATE);
        tunic.set(DataComponents.DYED_COLOR, new DyedItemColor(0xFF0000));
        helper.assertValueEqual(warnings(helper, tunic), List.of("Will be lost: Dye"), "warnings for a dyed tunic");
        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.set(DataComponents.BASE_COLOR, DyeColor.RED);
        helper.assertValueEqual(warnings(helper, shield), List.of("Durability falls from 336 to 150", "Will be lost: Banner Pattern"), "warnings for a painted shield");
        helper.assertFalse(craft(helper, tunic).has(DataComponents.DYED_COLOR), "a color nothing draws must not stay on the item");
        helper.succeed();
    }

    /** {@code allowVanillaEnchanting} on: everything our gear takes comes along, and the rest is warned about. */
    @GameTest(template = "empty")
    public static void enchantmentsComeAlongWhileOursCanHaveThem(GameTestHelper helper) {
        with(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING, true, () -> {
            Map<Item, List<ResourceKey<Enchantment>>> cases = Map.of(
                    Items.IRON_SWORD, List.of(Enchantments.SHARPNESS, Enchantments.LOOTING, Enchantments.SWEEPING_EDGE, Enchantments.MENDING),
                    Items.DIAMOND_PICKAXE, List.of(Enchantments.EFFICIENCY, Enchantments.FORTUNE, Enchantments.UNBREAKING),
                    Items.NETHERITE_AXE, List.of(Enchantments.SILK_TOUCH, Enchantments.SHARPNESS),
                    Items.STONE_HOE, List.of(Enchantments.EFFICIENCY),
                    Items.SHIELD, List.of(Enchantments.UNBREAKING, Enchantments.MENDING),
                    Items.IRON_BOOTS, List.of(Enchantments.PROTECTION, Enchantments.FEATHER_FALLING, Enchantments.SOUL_SPEED),
                    Items.IRON_HELMET, List.of(Enchantments.RESPIRATION, Enchantments.AQUA_AFFINITY, Enchantments.THORNS));
            cases.forEach((item, enchantments) -> {
                ItemStack source = new ItemStack(item);
                enchantments.forEach(enchantment -> source.enchant(holder(helper, enchantment), 1));
                ItemStack made = craft(helper, source);
                helper.assertValueEqual(made.get(DataComponents.ENCHANTMENTS), source.get(DataComponents.ENCHANTMENTS),
                        "enchantments of a converted " + item);
                helper.assertTrue(warnings(helper, source).stream().noneMatch(line -> line.startsWith("Will be lost")),
                        item + " loses " + warnings(helper, source));
                made.inventoryTick(helper.getLevel(), helper.makeMockPlayer(GameType.SURVIVAL), null);
                enchantments.forEach(enchantment -> helper.assertValueEqual(made.getEnchantmentLevel(holder(helper, enchantment)), 1,
                        enchantment.identifier() + " on a converted " + item + " after a tick"));
            });
            ItemStack odd = new ItemStack(Items.IRON_PICKAXE); // Only a command puts it there.
            odd.enchant(holder(helper, Enchantments.POWER), 2);
            odd.enchant(holder(helper, Enchantments.EFFICIENCY), 3);
            ItemStack made = craft(helper, odd);
            helper.assertValueEqual(made.getEnchantmentLevel(holder(helper, Enchantments.EFFICIENCY)), 3, "Efficiency");
            helper.assertValueEqual(made.getEnchantmentLevel(holder(helper, Enchantments.POWER)), 0, "Power on a pickaxe");
            helper.assertValueEqual(warnings(helper, odd), List.of("Will be lost: Power II"), "warnings for the odd pickaxe");
        });
        helper.succeed();
    }

    /** Off, as it is by default: none come along, each is named, and a curse stays all the same. */
    @GameTest(template = "empty")
    public static void enchantmentsStayBehindWhileOursCannotHaveThem(GameTestHelper helper) {
        with(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING, false, () -> {
            ItemStack sword = enchantedSword(helper);
            ItemStack made = craft(helper, sword);
            helper.assertTrue(made.is(ForgeweaveItems.TOOL_BROADSWORD.get()) && !made.isEnchanted(), "a plain broadsword, got " + made);
            helper.assertValueEqual(warnings(helper, sword), List.of("Will be lost: Sharpness III"), "warnings");

            ItemStack helmet = new ItemStack(Items.IRON_HELMET);
            helmet.enchant(holder(helper, Enchantments.BINDING_CURSE), 1);
            helper.assertValueEqual(craft(helper, helmet).getEnchantmentLevel(holder(helper, Enchantments.BINDING_CURSE)), 1,
                    "Curse of Binding");
        });
        helper.succeed();
    }

    // ---------------------------------------------------------------------- the parts of the result

    /** No part of anything that converts comes back out of a swap, whole or worn, and the finished item does not melt. */
    @GameTest(template = "empty")
    public static void noPartOfAConvertedItemComesBack(GameTestHelper helper) {
        for (Row row : rows()) {
            for (int damage : new int[] {0, 5}) {
                ItemStack made = craft(helper, damaged(row.from(), damage));
                ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.entryFor(made).orElseThrow();
                helper.assertTrue(MeltingRecipe.find(helper.getLevel().registryAccess(), made).isEmpty(), made + " must not melt");
                for (int slot = 0; slot < entry.slotCount(); slot++) {
                    ToolAssemblyRecipes.Exchange swap = swap(helper, made, entry.part(slot));
                    helper.assertFalse(swap.output().isEmpty(), "slot " + slot + " of a converted " + row.from() + " must swap: "
                            + (swap.rejection() == null ? "" : swap.rejection().getString()));
                    helper.assertValueEqual(swap.displacedParts().size(), 0, "parts back from slot " + slot + " of " + row.from());
                    helper.assertValueEqual(ToolAssemblyRecipes.usedUpConvertedParts(made, swap.output()).size(), 1,
                            "warnings for slot " + slot + " of " + row.from());
                    helper.assertValueEqual(ToolAssemblyRecipes.usedUpParts(made, swap.output()).size(), 0,
                            "warnings that repairing would help");
                }
            }
        }
        helper.succeed();
    }

    /** The mark is on the part, not on the tool: what the player puts in comes back like from any other tool. */
    @GameTest(template = "empty")
    public static void aPartPutInLaterComesBack(GameTestHelper helper) {
        ItemStack made = craft(helper, new ItemStack(Items.IRON_SHOVEL));
        Item head = ForgeweaveItems.PART_SHOVEL_HEAD.get();
        ItemStack cobalt = swap(helper, made, head).output();
        helper.assertValueEqual(cobalt.get(ForgeweaveDataComponents.CONVERTED_PARTS.get()), List.of(1, 2), "converted parts left");
        ToolAssemblyRecipes.Exchange back = exchange(helper, cobalt, ToolAssembly.part(head, "stone"));
        helper.assertValueEqual(back.displacedParts().size(), 1, "parts back");
        helper.assertTrue(back.displacedParts().getFirst().is(head)
                && id("cobalt").equals(back.displacedParts().getFirst().get(ForgeweaveDataComponents.MATERIAL.get())),
                "the cobalt head must come back, got " + back.displacedParts());
        ItemStack two = swap(helper, back.output(), ForgeweaveItems.PART_TOOL_BINDING.get()).output();
        ItemStack none = swap(helper, two, ForgeweaveItems.PART_TOOL_HANDLE.get()).output();
        helper.assertFalse(none.has(ForgeweaveDataComponents.CONVERTED_PARTS.get()), "with every part replaced nothing is left of the mark");
        helper.succeed();
    }

    // ---------------------------------------------------------------------- what must not be lost

    /** Anything on the item that is not in the table of what comes along keeps the item as it is. */
    @GameTest(template = "empty")
    public static void anItemWithMoreOnItStaysWhatItIs(GameTestHelper helper) {
        CompoundTag data = new CompoundTag();
        data.putInt("souls", 12);
        Map<String, Consumer<ItemStack>> extras = Map.of(
                "custom data", stack -> stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data)),
                "lore", stack -> stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("A gift")))),
                "unbreakable", stack -> stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE),
                "a longer durability", stack -> stack.set(DataComponents.MAX_DAMAGE, 5000),
                "another mod's component", stack -> stack.set(ForgeweaveDataComponents.ENERGY.get(), 100));
        extras.forEach((what, put) -> {
            ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE);
            put.accept(stack);
            assertStays(helper, stack, "a pickaxe with " + what);
        });
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- other mods

    @GameTest(template = "empty")
    public static void anotherModsPlainGearConverts(GameTestHelper helper) {
        for (Row row : List.of(
                new Row(foreign("steel_pickaxe"), ForgeweaveItems.TOOL_PICKAXE.get(), List.of("steel", "wood", "wood")),
                new Row(foreign("steel_axe"), ForgeweaveItems.TOOL_HATCHET.get(), List.of("steel", "wood", "wood")),
                new Row(foreign("steel_chestplate"), ForgeweaveItems.ARMOR_CHESTPLATE.get(), List.of("steel", "wood")))) {
            ItemStack made = craft(helper, new ItemStack(row.from()));
            helper.assertTrue(made.is(row.to()), row.from() + " must become " + row.to() + ", got " + made);
            helper.assertValueEqual(materials(made), row.parts(), "parts of a converted " + row.from());
        }
        helper.succeed();
    }

    /** An ability, reach, another swing, an energy buffer, a plate it never was, one of vanilla's components too many, or an unknown tier. */
    @GameTest(template = "empty")
    public static void anotherModsSpecialGearStaysWhatItIs(GameTestHelper helper) {
        for (String item : List.of("blink_pickaxe", "steel_dagger", "steel_pike", "powered_pickaxe", "studded_coat",
                "eternal_pickaxe", "tasty_pickaxe", "storied_pickaxe", "steel_paxel", "strange_pickaxe", "alloy_pickaxe")) {
            assertStays(helper, new ItemStack(foreign(item)), item);
        }
        helper.succeed();
    }

    /** A rule lets one through, and a tool that would stay in the grid does not. */
    @GameTest(template = "empty")
    public static void aRuleAddsAnItemAndTheTagRefusesOne(GameTestHelper helper) {
        ItemStack ruled = new ItemStack(foreign("ruled_pickaxe"));
        helper.assertValueEqual(materials(craft(helper, ruled)), List.of("steel", "wood", "wood"), "parts of the ruled pickaxe");
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        CraftingMenu menu = table(helper, player);
        menu.getSlot(5).set(ruled);
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertValueEqual(player.getInventory().countItem(ForgeweaveItems.TOOL_PICKAXE.get()), 1, "pickaxes made");
        helper.assertTrue(menu.slots.subList(0, 10).stream().noneMatch(slot -> slot.hasItem()), "the old pickaxe must not stay in the grid");
        helper.assertValueEqual(materials(craft(helper, new ItemStack(foreign("hunting_bow")))), List.of("wood", "wood", "string"),
                "parts of a bow with a rule for its kind and its material");
        assertStays(helper, new ItemStack(Items.CHAINMAIL_HELMET), "a tagged item with a rule");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anotherModsRecipeForTheSameItemGoesFirst(GameTestHelper helper) {
        ItemStack shovel = new ItemStack(foreign("steel_shovel"));
        helper.assertTrue(GearConversion.of(registries(helper), shovel).isPresent(), "the shovel would convert");
        ItemStack made = craft(helper, shovel);
        helper.assertTrue(made.is(ForgeweaveItems.INGOT_STEEL.get()), "the other recipe must win, got " + made);
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- the options

    @GameTest(template = "empty")
    public static void switchedOffNothingConvertsAndTheViewersHideIt(GameTestHelper helper) {
        for (ModConfigSpec.BooleanValue option : List.of(ForgeweaveConfig.GEAR_CONVERSION, ForgeweaveConfig.CLASSIC)) {
            helper.assertFalse(hiddenFromViewers(helper), "the recipe must be listed while it works");
            with(option, option == ForgeweaveConfig.CLASSIC, () -> {
                rows().forEach(row -> assertStays(helper, new ItemStack(row.from()), row.from() + " with the option off"));
                helper.assertTrue(hiddenFromViewers(helper), "the recipe must be hidden");
                helper.assertValueEqual(GearConversion.examples(registries(helper)).size(), 0, "examples");
            });
        }
        helper.succeed();
    }

    /** Vanilla gear that {@code disableReplacedGear} switches off converts like any other. */
    @GameTest(template = "empty")
    public static void switchedOffVanillaGearStillConverts(GameTestHelper helper) {
        with(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING, true, () -> with(ForgeweaveConfig.DISABLE_REPLACED_GEAR, true, () -> {
            for (Row row : rows()) {
                ItemStack source = damaged(row.from(), 5);
                source.enchant(holder(helper, Enchantments.UNBREAKING), 2);
                ItemStack made = craft(helper, source);
                helper.assertTrue(made.is(row.to()), row.from() + " must convert, got " + made);
                helper.assertValueEqual(made.getEnchantmentLevel(holder(helper, Enchantments.UNBREAKING)), 2, "Unbreaking on " + made);
            }
        }));
        helper.succeed();
    }

    /** A family or a material group that is off makes nothing here either. */
    @GameTest(template = "empty")
    public static void whatCannotBeBuiltCannotBeConverted(GameTestHelper helper) {
        with(ForgeweaveConfig.ARMOR, false, () -> {
            assertStays(helper, new ItemStack(Items.IRON_HELMET), "a helmet without the armor family");
            helper.assertFalse(craft(helper, new ItemStack(Items.IRON_PICKAXE)).isEmpty(), "tools still convert");
        });
        with(ForgeweaveConfig.MODERN_MATERIALS, false, () -> {
            assertStays(helper, new ItemStack(Items.DIAMOND_PICKAXE), "a diamond pickaxe without the modern materials");
            helper.assertFalse(craft(helper, new ItemStack(Items.IRON_PICKAXE)).isEmpty(), "iron still converts");
        });
        helper.succeed();
    }

    /** One page for the viewers, with every item next to what it becomes. */
    @GameTest(template = "empty")
    public static void theViewersListEveryRowOnce(GameTestHelper helper) {
        Map<Item, Item> listed = GearConversion.examples(registries(helper)).stream()
                .filter(example -> BuiltInRegistries.ITEM.getKey(example.input().getItem()).getNamespace().equals("minecraft"))
                .collect(Collectors.toMap(example -> example.input().getItem(), example -> example.output().getItem()));
        helper.assertValueEqual(listed, rows().stream().collect(Collectors.toMap(Row::from, Row::to)), "vanilla items listed");
        helper.succeed();
    }

    // ----------------------------------------------------------------------------------- helpers

    private static void with(ModConfigSpec.BooleanValue option, boolean value, Runnable test) {
        boolean before = option.get();
        option.set(value);
        try {
            test.run();
        } finally {
            option.set(before);
        }
    }

    private static boolean hiddenFromViewers(GameTestHelper helper) {
        return RecipeViewerContent.disabledCrafting(helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING)).stream()
                .anyMatch(holder -> holder.id().identifier().equals(id("gear_conversion")));
    }

    private static void assertStays(GameTestHelper helper, ItemStack stack, String what) {
        ItemStack made = craft(helper, stack);
        helper.assertTrue(made.isEmpty(), what + " must not convert, got " + made);
    }

    /** A crafting table that {@code player} has open. */
    private static CraftingMenu table(GameTestHelper helper, ServerPlayer player) {
        CraftingMenu menu = new CraftingMenu(1, player.getInventory(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1))));
        player.containerMenu = menu;
        return menu;
    }

    /** What a player's crafting table shows for {@code items}. */
    private static ItemStack craft(GameTestHelper helper, ItemStack... items) {
        ServerPlayer player = PLAYERS.computeIfAbsent(helper, GameTestHelper::makeMockServerPlayerInLevel);
        CraftingMenu menu = table(helper, player);
        for (int slot = 0; slot < items.length; slot++) {
            menu.getSlot(1 + slot).set(items[slot].copy());
        }
        player.containerMenu = player.inventoryMenu;
        return menu.getSlot(0).getItem().copy();
    }

    /** What the recipes make of {@code item} when no player is there. */
    private static ItemStack craftUnseen(GameTestHelper helper, ItemStack item) {
        CraftingInput input = CraftingInput.of(1, 1, List.of(item));
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static ItemStack enchantedSword(GameTestHelper helper) {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(holder(helper, Enchantments.SHARPNESS), 3);
        return sword;
    }

    private static List<String> warnings(GameTestHelper helper, ItemStack stack) {
        return GearConversion.of(registries(helper), stack).orElseThrow().warnings().stream().map(Component::getString).toList();
    }

    /** Swaps {@code part} for one of a material nothing vanilla is made of, and that has the stats for it. */
    private static ToolAssemblyRecipes.Exchange swap(GameTestHelper helper, ItemStack gear, Item part) {
        return exchange(helper, gear, ToolAssembly.part(part, ((PartItem) part).kind() == PartItem.Kind.BOWSTRING ? "vine" : "cobalt"));
    }

    private static ToolAssemblyRecipes.Exchange exchange(GameTestHelper helper, ItemStack gear, ItemStack part) {
        return ToolAssemblyRecipes.resolveExchange(registries(helper), gear, List.of(part), true).orElseThrow();
    }

    private static ItemStack damaged(Item item, int damage) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(damage);
        return stack;
    }

    private static List<String> materials(ItemStack stack) {
        return Optional.ofNullable(stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()))
                .map(materials -> materials.parts().stream().map(Identifier::getPath).toList()).orElse(List.of());
    }

    /** An item of the test addon's {@code ForeignTools}, which this source set cannot see. */
    private static Item foreign(String name) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("gametest_addon", name)).orElseThrow();
    }

    private static Holder<Enchantment> holder(GameTestHelper helper, ResourceKey<Enchantment> enchantment) {
        return registries(helper).lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment);
    }

    private static HolderLookup.Provider registries(GameTestHelper helper) {
        return helper.getLevel().registryAccess();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }
}
