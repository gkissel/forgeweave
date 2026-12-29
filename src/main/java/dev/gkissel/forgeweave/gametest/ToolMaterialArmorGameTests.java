package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameType;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trait.TraitSides;

/**
 * Every material that makes a tool head makes armor (docs/SCOPE.md, "Every tool material makes armor").
 * Built the way a player builds it: carved at the Part Builder, assembled at the station, worn.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ToolMaterialArmorGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    /** Suppliers, because this class loads while the mod is built and no item exists yet. */
    private static final List<Supplier<Item>> PLATING_PATTERNS = List.of(ForgeweaveItems.PATTERN_PLATING_HELMET,
            ForgeweaveItems.PATTERN_PLATING_CHESTPLATE, ForgeweaveItems.PATTERN_PLATING_LEGGINGS,
            ForgeweaveItems.PATTERN_PLATING_BOOTS);
    private static final List<EquipmentSlot> SLOTS =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    /** What had a tool head and no plating before the rule, and loads without another mod. */
    private static final List<String> NEWCOMERS = List.of("wood", "bamboo", "paper", "sponge", "firewood", "cactus",
            "netherrack", "chorus", "slime", "blueslime", "magmaslime", "stone", "flint", "basalt", "bone",
            "necrotic_bone", "prismarine", "endstone", "slimewood");

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static Material material(GameTestHelper helper, String name) {
        return helper.getLevel().registryAccess().lookupOrThrow(Material.REGISTRY)
                .getValueOrThrow(ResourceKey.create(Material.REGISTRY, id(name)));
    }

    /** Every carved tool material pays for all four platings with its own items, obsidian included. */
    @GameTest(template = "empty")
    public static void everyCarvedToolMaterialStampsAllFourPlatings(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<String> made = new ArrayList<>();
        helper.getLevel().registryAccess().lookupOrThrow(Material.REGISTRY).listElements().forEach(holder -> {
            Material material = holder.value();
            // The materials of the test addon and of the test datapack make tools only, which they may choose.
            Identifier name = holder.key().identifier();
            if (!name.getNamespace().equals(Forgeweave.MODID) || name.getPath().startsWith("gametest_") || material.head().isEmpty() || !PartBuilderRecipes.craftableInPartBuilder(material)) {
                return;
            }
            Material.CraftingItem item = material.craftingItems().getFirst();
            for (Supplier<Item> supplier : PLATING_PATTERNS) {
                Item pattern = supplier.get();
                int cost = PartBuilderRecipes.patternCost(new ItemStack(pattern)).orElseThrow();
                ItemStack paid = first(item.ingredient()).copyWithCount(PartBuilderRecipes.computeCost(cost, item.value()).itemsNeeded());
                ItemStack plating = ArmorPartGameTests.craft(helper, player, pattern, paid);
                helper.assertTrue(holder.key().identifier().equals(plating.get(ForgeweaveDataComponents.MATERIAL.get())),
                        paid + " must pay for " + pattern + ", got " + plating);
            }
            made.add(holder.key().identifier().getPath());
        });
        helper.assertTrue(made.containsAll(List.of("wood", "stone", "obsidian", "emerald")) && made.size() >= 25,
                "expected every carved tool material, got " + made);
        helper.succeed();
    }

    private static ItemStack first(Ingredient ingredient) {
        return new ItemStack(ingredient.items().findFirst().orElseThrow());
    }

    /** 24 planks, two trips to the stations and a full wooden set on a real player. */
    @GameTest(template = "empty")
    public static void aWoodenSetIsCarvedAssembledAndWorn(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        helper.assertFalse(ArmorPartGameTests.craft(helper, player, ForgeweaveItems.PATTERN_MAILLE.get(),
                new ItemStack(Items.OAK_PLANKS, 2)).isEmpty(), "two planks must make a maille");

        assertWorn(helper, player, ToolConstants.ARMOR, 5.0F, "wood", "wood");
        assertWorn(helper, player, ToolConstants.HEAVY_ARMOR, 7.0F, "wood", "wood", "wood");
        helper.succeed();
    }

    static void assertWorn(GameTestHelper helper, ServerPlayer player, List<ToolConstants.Entry> pieces,
            float armor, String... materials) {
        for (int i = 0; i < pieces.size(); i++) {
            ItemStack piece = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                    ToolAssembly.entryOf(pieces.get(i)), List.of(materials));
            player.setItemSlot(SLOTS.get(i), piece);
        }
        player.doTick();
        double worn = player.getAttributeValue(Attributes.ARMOR);
        helper.assertTrue(Math.abs(worn - armor) < 1.0e-3,
                "a worn set of " + Arrays.toString(materials) + " must give " + armor + " armor, got " + worn);
    }

    /**
     * Heavy armor that was built while its large plate's material made no plating. The plate counted as 0
     * armor and gave the material's general traits. The first tick may only add to that: no armor, no trait
     * that works worn, no modifier and no modifier slot may go.
     */
    @GameTest(template = "empty")
    public static void heavyArmorFromBeforeTheRuleLosesNothing(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        for (String plate : NEWCOMERS) {
            for (ToolConstants.Entry entry : ToolConstants.HEAVY_ARMOR) {
                ItemStack piece = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                        ToolAssembly.entryOf(entry), List.of("iron", "iron", plate));
                Material.PlatingPiece iron = ArmorStats.piece(entry, material(helper, "iron")).orElseThrow();
                List<Identifier> traits = new ArrayList<>(List.of(id("projectile_protection")));
                traits.addAll(plateTraitsBefore(helper, plate));
                // 1.4 with an iron plate, a quarter of the extra 0.4 less with none, and Overslime's own price.
                float before = iron.armor() * 1.3F - (traits.contains(id("overslime")) ? 0.5F : 0.0F);
                piece.set(ForgeweaveDataComponents.ARMOR_STATS.get(), new ArmorStats(before, 0.0F, 0.0F,
                        iron.durability(), Optional.of(ArmorStats.Kept.NOTHING)));
                piece.set(ForgeweaveDataComponents.TRAITS.get(), traits);
                piece.setDamageValue(20);
                List<ModifierEntry> modifiers = List.of(new ModifierEntry(id("fire_protection"), 1));
                piece.set(ForgeweaveDataComponents.MODIFIERS.get(), modifiers);
                int slots = ForgeweaveModifiers.freeSlots(piece);

                ToolAssemblyRecipes.refreshStats(helper.getLevel().registryAccess(), piece);

                String what = entry.id() + " with a " + plate + " large plate";
                helper.assertTrue(piece.get(ForgeweaveDataComponents.ARMOR_STATS.get()).armor() >= before - 1.0e-4F,
                        what + " had " + before + " armor, now " + piece.get(ForgeweaveDataComponents.ARMOR_STATS.get()));
                helper.assertTrue(piece.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of())
                                .containsAll(traits.stream().filter(trait -> !TraitSides.idleOnArmor(trait)).toList()),
                        what + " had " + traits + ", now " + piece.get(ForgeweaveDataComponents.TRAITS.get()));
                helper.assertTrue(ForgeweaveModifiers.freeSlots(piece) >= slots && modifiers.equals(ForgeweaveModifiers.of(piece)),
                        what + " had " + slots + " free slots, now " + ForgeweaveModifiers.freeSlots(piece));
                helper.assertTrue(piece.getDamageValue() == 20 && piece.getMaxDamage() == iron.durability(),
                        what + " must keep its wear, got " + piece.getDamageValue() + " of " + piece.getMaxDamage());
            }
        }
        helper.succeed();
    }

    /** A magma slime shield still sets whoever hits it on fire, and worn magma slime shows only what works worn. */
    @GameTest(template = "empty")
    public static void aMagmaSlimeShieldKeepsFlammableAndArmorDoesNotShowIt(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<Identifier> shield = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(ToolConstants.SHIELD), List.of("magmaslime", "magmaslime", "magmaslime"))
                .getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of());
        helper.assertTrue(shield.equals(List.of(id("flammable"), id("fire_protection"))), "the shield has " + shield);
        List<Identifier> worn = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(),
                ToolAssembly.entryOf(ToolConstants.HEAVY_CHESTPLATE), List.of("magmaslime", "magmaslime", "magmaslime"))
                .getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of());
        helper.assertTrue(worn.equals(List.of(id("fire_protection"))), "the chestplate has " + worn);
        helper.succeed();
    }

    /** Bone, cactus, chorus and necrotic bone had an armor list already. The others gave what is general. */
    private static List<Identifier> plateTraitsBefore(GameTestHelper helper, String plate) {
        Material.Traits traits = material(helper, plate).traits();
        return List.of("bone", "cactus", "chorus", "necrotic_bone").contains(plate) ? traits.armor() : traits.general();
    }
}
