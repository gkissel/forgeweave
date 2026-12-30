package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterials;
import net.minecraft.world.item.armortrim.TrimPatterns;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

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

    private static final Map<String, List<Item>> VANILLA_TOOLS = Map.of(
            "wood", List.of(Items.WOODEN_PICKAXE, Items.WOODEN_SHOVEL, Items.WOODEN_AXE, Items.WOODEN_HOE, Items.WOODEN_SWORD),
            "stone", List.of(Items.STONE_PICKAXE, Items.STONE_SHOVEL, Items.STONE_AXE, Items.STONE_HOE, Items.STONE_SWORD),
            "iron", List.of(Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_AXE, Items.IRON_HOE, Items.IRON_SWORD),
            "diamond", List.of(Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_AXE, Items.DIAMOND_HOE, Items.DIAMOND_SWORD),
            "netherite", List.of(Items.NETHERITE_PICKAXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_AXE, Items.NETHERITE_HOE,
                    Items.NETHERITE_SWORD));

    private static final Map<String, List<Item>> VANILLA_ARMOR = Map.of(
            "leather", List.of(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS),
            "iron", List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS),
            "diamond", List.of(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS),
            "netherite", List.of(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS));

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
        rows.add(new Row(Items.SHIELD, ForgeweaveItems.TOOL_SHIELD.get(), List.of("wood", "wood", "wood")));
        return rows;
    }

    // ------------------------------------------------------------------------------- the table

    @GameTest(template = "empty")
    public static void everyPlainToolBecomesOursWithAHeadOfItsMaterial(GameTestHelper helper) {
        assertRows(helper, rows().stream().filter(row -> !(row.from() instanceof ArmorItem)).toList(), 5 * 5 + 1);
    }

    @GameTest(template = "empty")
    public static void everyPlainArmorPieceBecomesOursWithAPlatingOfItsMaterial(GameTestHelper helper) {
        assertRows(helper, rows().stream().filter(row -> row.from() instanceof ArmorItem).toList(), 4 * 4);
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
            helper.assertTrue(ItemStack.matches(unmarked, built),
                    "a converted " + row.from() + " must be what a station builds of the same parts, got "
                            + unmarked.getComponentsPatch() + " and not " + built.getComponentsPatch());
        }
        helper.succeed();
    }

    /** Gold and scute are no material here, chain is no plate, a wooden shortbow wears out in 35 shots, and the rest has no equal or needs the Tool Forge. */
    @GameTest(template = "empty")
    public static void whatHasNoEqualStaysWhatItIs(GameTestHelper helper) {
        List<Item> stay = List.of(Items.GOLDEN_PICKAXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_AXE, Items.GOLDEN_HOE, Items.GOLDEN_SWORD,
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
        CraftingMenu menu = new CraftingMenu(1, player.getInventory(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(pos)));
        menu.getSlot(5).set(new ItemStack(Items.STONE_PICKAXE));
        helper.assertTrue(menu.getSlot(0).getItem().is(ForgeweaveItems.TOOL_PICKAXE.get()), "the table must show the result");
        menu.getSlot(6).set(new ItemStack(Items.STICK));
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "a tool that is not alone must not convert");
        menu.getSlot(6).set(ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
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
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CraftingStationBlockEntity station = helper.getBlockEntity(pos);
        CraftingStationMenu menu = new CraftingStationMenu(1, player.getInventory(), station.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(pos)), null);
        menu.getSlot(4).set(new ItemStack(Items.IRON_SWORD));
        menu.broadcastChanges();
        menu.clicked(CraftingStationMenu.OUTPUT_SLOT, 0, ClickType.QUICK_MOVE, player);
        helper.assertValueEqual(player.getInventory().countItem(ForgeweaveItems.TOOL_BROADSWORD.get()), 1, "broadswords made");
        helper.assertTrue(menu.getSlot(4).getItem().isEmpty(), "the sword must be spent");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void theCrafterConvertsToo(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, Blocks.CRAFTER);
        CrafterBlockEntity crafter = helper.getBlockEntity(pos);
        crafter.setItem(0, new ItemStack(Items.IRON_CHESTPLATE));
        helper.assertTrue(CrafterBlock.getPotentialResults(helper.getLevel(), crafter.asCraftInput())
                        .map(recipe -> recipe.value().assemble(crafter.asCraftInput(), registries(helper)))
                        .orElse(ItemStack.EMPTY).is(ForgeweaveItems.ARMOR_CHESTPLATE.get()),
                "a crafter must see the conversion");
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
        helper.assertValueEqual(lost(helper, plate), List.of(), "warnings");
        helper.succeed();
    }

    /** What our gear cannot show is named in the preview. */
    @GameTest(template = "empty")
    public static void dyeAndBannerAreWarnedAbout(GameTestHelper helper) {
        ItemStack tunic = new ItemStack(Items.LEATHER_CHESTPLATE);
        tunic.set(DataComponents.DYED_COLOR, new DyedItemColor(0xFF0000, true));
        helper.assertValueEqual(lost(helper, tunic), List.of("Dye"), "warnings for a dyed tunic");
        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.set(DataComponents.BASE_COLOR, DyeColor.RED);
        helper.assertValueEqual(lost(helper, shield), List.of("Banner Pattern"), "warnings for a painted shield");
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
                helper.assertValueEqual(lost(helper, source), List.of(), "warnings for " + item);
                made.inventoryTick(helper.getLevel(), helper.makeMockPlayer(GameType.SURVIVAL), 0, false);
                enchantments.forEach(enchantment -> helper.assertValueEqual(made.getEnchantmentLevel(holder(helper, enchantment)), 1,
                        enchantment.location() + " on a converted " + item + " after a tick"));
            });
            ItemStack odd = new ItemStack(Items.IRON_PICKAXE); // Only a command puts it there.
            odd.enchant(holder(helper, Enchantments.POWER), 2);
            odd.enchant(holder(helper, Enchantments.EFFICIENCY), 3);
            ItemStack made = craft(helper, odd);
            helper.assertValueEqual(made.getEnchantmentLevel(holder(helper, Enchantments.EFFICIENCY)), 3, "Efficiency");
            helper.assertValueEqual(made.getEnchantmentLevel(holder(helper, Enchantments.POWER)), 0, "Power on a pickaxe");
            helper.assertValueEqual(lost(helper, odd), List.of("Power II"), "warnings for the odd pickaxe");
        });
        helper.succeed();
    }

    /** Off, as it is by default: none come along, each is named, and a curse stays all the same. */
    @GameTest(template = "empty")
    public static void enchantmentsStayBehindWhileOursCannotHaveThem(GameTestHelper helper) {
        with(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING, false, () -> {
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            sword.enchant(holder(helper, Enchantments.SHARPNESS), 3);
            ItemStack made = craft(helper, sword);
            helper.assertTrue(made.is(ForgeweaveItems.TOOL_BROADSWORD.get()) && !made.isEnchanted(), "a plain broadsword, got " + made);
            helper.assertValueEqual(lost(helper, sword), List.of("Sharpness III"), "warnings");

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
                "unbreakable", stack -> stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true)),
                "fire resistance", stack -> stack.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE),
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

    /** An ability, reach, another swing, an energy buffer, or a plate the item never was. */
    @GameTest(template = "empty")
    public static void anotherModsSpecialGearStaysWhatItIs(GameTestHelper helper) {
        for (String item : List.of("blink_pickaxe", "steel_dagger", "steel_pike", "powered_pickaxe", "studded_coat")) {
            assertStays(helper, new ItemStack(foreign(item)), item);
        }
        helper.succeed();
    }

    /** A rule lets one through, and a tool that would stay in the grid does not. */
    @GameTest(template = "empty")
    public static void aRuleAddsAnItemAndTheTagRefusesOne(GameTestHelper helper) {
        ItemStack ruled = new ItemStack(foreign("ruled_pickaxe"));
        helper.assertValueEqual(materials(craft(helper, ruled)), List.of("steel", "wood", "wood"), "parts of the ruled pickaxe");
        CraftingInput input = CraftingInput.of(1, 1, List.of(ruled));
        helper.assertValueEqual(materials(craft(helper, new ItemStack(foreign("hunting_bow")))), List.of("wood", "wood", "string"),
                "parts of a bow with a rule for its kind and its material");
        helper.assertTrue(helper.getLevel().getRecipeManager().getRemainingItemsFor(RecipeType.CRAFTING, input, helper.getLevel())
                .stream().allMatch(ItemStack::isEmpty), "the pickaxe must not stay in the grid");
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
        return RecipeViewerContent.disabledCrafting(helper.getLevel().getRecipeManager()).stream()
                .anyMatch(holder -> holder.id().equals(id("gear_conversion")));
    }

    private static void assertStays(GameTestHelper helper, ItemStack stack, String what) {
        ItemStack made = craft(helper, stack);
        helper.assertTrue(made.isEmpty(), what + " must not convert, got " + made);
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack... items) {
        List<ItemStack> grid = new ArrayList<>(List.of(items));
        while (grid.size() < 9) {
            grid.add(ItemStack.EMPTY);
        }
        CraftingInput input = CraftingInput.of(3, 3, grid);
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input, registries(helper))).orElse(ItemStack.EMPTY);
    }

    private static List<String> lost(GameTestHelper helper, ItemStack stack) {
        return GearConversion.of(registries(helper), stack).orElseThrow().lost().stream().map(Component::getString).toList();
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
                .map(materials -> materials.parts().stream().map(ResourceLocation::getPath).toList()).orElse(List.of());
    }

    /** An item of the test addon's {@code ForeignTools}, which this source set cannot see. */
    private static Item foreign(String name) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("gametest_addon", name)).orElseThrow();
    }

    private static Holder<Enchantment> holder(GameTestHelper helper, ResourceKey<Enchantment> enchantment) {
        return registries(helper).lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment);
    }

    private static HolderLookup.Provider registries(GameTestHelper helper) {
        return helper.getLevel().registryAccess();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }
}
