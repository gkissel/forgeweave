package dev.gkissel.forgeweave.modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;

import dev.gkissel.forgeweave.combat.Protection;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The numbers and recipes of the worn upgrades of issues #1352 and #1498 and of issue #1495's Night Vision.
 * What each one does to a player is
 * {@code gametest.WornModifierGameTests}.
 */
class WornModifiersTest {

    /** The maintainer's table: item, items per level, levels. */
    private record Row(Item item, int perLevel, int levels) {}

    private static final Map<String, Row> TABLE = Map.ofEntries(
            Map.entry("plated", new Row(Items.ARMADILLO_SCUTE, 4, 1)),
            Map.entry("toughened", new Row(Items.NETHERITE_SCRAP, 1, 2)),
            Map.entry("vital", new Row(Items.GOLDEN_APPLE, 1, 1)),
            Map.entry("swift", new Row(Items.SUGAR, 16, 3)),
            Map.entry("springy", new Row(Items.RABBIT_FOOT, 1, 2)),
            Map.entry("high_step", new Row(Items.SCAFFOLDING, 8, 1)),
            Map.entry("soft_landing", new Row(Items.FEATHER, 8, 4)),
            Map.entry("tidewalker", new Row(Items.NAUTILUS_SHELL, 1, 3)),
            Map.entry("deep_breath", new Row(Items.PUFFERFISH, 1, 3)),
            Map.entry("buoyant", new Row(Items.DRIED_KELP, 16, 1)),
            Map.entry("gilded", new Row(Items.GILDED_BLACKSTONE, 1, 1)),
            Map.entry("guarded_gaze", new Row(Items.CARVED_PUMPKIN, 1, 1)),
            // Issue #1495.
            Map.entry("night_vision", new Row(Items.GOLDEN_CARROT, 8, 1)),
            // Issue #1498.
            Map.entry("deft", new Row(Items.REDSTONE_BLOCK, 4, 2)),
            Map.entry("hushed", new Row(Items.ECHO_SHARD, 1, 1)),
            Map.entry("double_jump", new Row(Items.WIND_CHARGE, 8, 1)),
            Map.entry("slow_glide", new Row(Items.PHANTOM_MEMBRANE, 4, 1)),
            Map.entry("water_walking", new Row(Items.LILY_PAD, 8, 1)));

    private static RegistryOps<JsonElement> ops;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ops = RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("forgeweave", path);
    }

    private static ModifierRecipe shippedRecipe(String name) throws Exception {
        try (InputStream in = WornModifiersTest.class.getResourceAsStream(
                "/data/forgeweave/forgeweave/modifier_recipe/" + name + ".json")) {
            return ModifierRecipe.CODEC.parse(ops,
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))).getOrThrow();
        }
    }

    @Test
    void everyRecipeCostsAndCapsWhatTheMaintainerApproved() throws Exception {
        for (Map.Entry<String, Row> entry : TABLE.entrySet()) {
            String name = entry.getKey();
            Row row = entry.getValue();
            ModifierRecipe recipe = shippedRecipe(name);
            assertEquals(id(name), recipe.modifier());
            assertTrue(recipe.matches(new ItemStack(row.item())), name + " takes " + row.item());
            assertEquals(1, recipe.cost(), name + ": one item is one unit, so progress shows");
            assertEquals(row.perLevel(), ForgeweaveModifiers.get(id(name)).unitsPerLevel(), name + " items per level");
            assertEquals(row.perLevel() * row.levels(), recipe.maxLevel(), name + " cap in items");
            assertEquals(row.levels(), recipe.levelsReached(recipe.maxLevel()), name + " levels");
            assertEquals(row.levels(), ForgeweaveModifiers.occupiedSlots(id(name), recipe.maxLevel()), name + ": one slot a level");
        }
    }

    /** Issue #1500: each heart buys one level, and only on a piece that has the level before it. */
    @Test
    void eachHeartBuysTheLevelAfterTheOneItNeeds() throws Exception {
        Map<String, Item> hearts = Map.of("vital_2_feral_heart", ForgeweaveItems.FERAL_HEART.get(),
                "vital_3_sovereign_heart", ForgeweaveItems.SOVEREIGN_HEART.get());
        for (Map.Entry<String, Item> heart : hearts.entrySet()) {
            ModifierRecipe recipe = shippedRecipe(heart.getKey());
            assertEquals(WornModifiers.VITAL_ID, recipe.modifier());
            assertTrue(recipe.matches(new ItemStack(heart.getValue())), heart.getKey());
            assertFalse(recipe.matches(new ItemStack(Items.GOLDEN_APPLE)), heart.getKey());
            assertEquals(1, recipe.cost());
            assertEquals(1, recipe.maxLevel() - recipe.requiresLevel(), heart.getKey() + " buys one level");
        }
        assertEquals(0, shippedRecipe("vital").requiresLevel(), "the golden apple still starts it");
        assertEquals(3, shippedRecipe("vital_3_sovereign_heart").maxLevel());
        assertEquals(3, ForgeweaveModifiers.occupiedSlots(WornModifiers.VITAL_ID, 3), "one slot a level");
    }

    /** The attributes {@code name} at {@code units} items puts on the wearer of {@code slot}. */
    private static ItemAttributeModifiers attributes(String name, int units, EquipmentSlot slot) {
        ItemStack piece = new ItemStack(ForgeweaveItems.ARMOR_BOOTS.get());
        piece.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id(name), units)));
        ItemAttributeModifiers.Builder out = ItemAttributeModifiers.builder();
        ForgeweaveModifiers.armorAttributes(piece, slot, out);
        return out.build();
    }

    private static void assertAttribute(String name, int units, Holder<Attribute> attribute, double amount,
            AttributeModifier.Operation operation) {
        List<ItemAttributeModifiers.Entry> found = attributes(name, units, EquipmentSlot.FEET).modifiers().stream()
                .filter(entry -> entry.attribute().is(attribute)).toList();
        assertEquals(1, found.size(), name + " grants " + attribute);
        assertEquals(amount, found.getFirst().modifier().amount(), 1e-6, name + " at " + units);
        assertEquals(operation, found.getFirst().modifier().operation(), name);
    }

    @Test
    void theAttributeNumbersPerLevel() {
        AttributeModifier.Operation add = AttributeModifier.Operation.ADD_VALUE;
        assertAttribute("vital", 1, Attributes.MAX_HEALTH, 2.0, add);
        assertAttribute("vital", 2, Attributes.MAX_HEALTH, 4.0, add);
        assertAttribute("vital", 3, Attributes.MAX_HEALTH, 6.0, add);
        assertAttribute("swift", 16, Attributes.MOVEMENT_SPEED, 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        assertAttribute("swift", 48, Attributes.MOVEMENT_SPEED, 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        assertAttribute("springy", 2, Attributes.SAFE_FALL_DISTANCE, 2.0, add);
        assertAttribute("high_step", 8, Attributes.STEP_HEIGHT, 0.5, add);
        assertAttribute("tidewalker", 1, Attributes.WATER_MOVEMENT_EFFICIENCY, 1.0 / 3.0, add);
        assertAttribute("tidewalker", 3, Attributes.WATER_MOVEMENT_EFFICIENCY, 1.0, add);
        assertAttribute("deep_breath", 3, Attributes.OXYGEN_BONUS, 3.0, add);
        assertAttribute("deft", 4, Attributes.BLOCK_BREAK_SPEED, 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        assertAttribute("deft", 8, Attributes.BLOCK_BREAK_SPEED, 0.2, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    /** A half-paid level of a modifier that either works or does not grants nothing. */
    @Test
    void anUnfinishedHighStepOrBuoyantDoesNothing() {
        assertTrue(attributes("high_step", 7, EquipmentSlot.FEET).modifiers().isEmpty());

        ItemStack chestplate = new ItemStack(ForgeweaveItems.ARMOR_CHESTPLATE.get());
        chestplate.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(WornModifiers.BUOYANT_ID, 15)));
        assertFalse(WornModifiers.complete(chestplate, WornModifiers.BUOYANT_ID));
        chestplate.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(WornModifiers.BUOYANT_ID, 16)));
        assertTrue(WornModifiers.complete(chestplate, WornModifiers.BUOYANT_ID));
    }

    @Test
    void platedAndToughenedArmorNumbers() {
        assertEquals(1.0F, WornModifiers.PLATED.armorBonus(4), 1e-6F);
        assertEquals(0.25F, WornModifiers.PLATED.armorBonus(1), 1e-6F);
        assertEquals(2.0F, WornModifiers.TOUGHENED.armorToughnessBonus(2), 1e-6F);
    }

    /** Each level of Springy raises a jump by exactly one block, which no flat strength a level would. */
    @Test
    void springyJumpsOneBlockHigherPerLevel() {
        double plain = WornModifiers.jumpHeight(0.42);
        assertEquals(1.2522, plain, 1e-3, "vanilla's own jump");
        assertEquals(plain + 1.0, WornModifiers.jumpHeight(0.42 + WornModifiers.springyJumpStrength(1)), 1e-3);
        assertEquals(plain + 2.0, WornModifiers.jumpHeight(0.42 + WornModifiers.springyJumpStrength(2)), 1e-3);
    }

    /** 3 protection a level is Feather Falling's own 12%. */
    @Test
    void softLandingIsTwelvePercentPerLevel() {
        for (int level = 1; level <= 4; level++) {
            Protection seam = (Protection) WornModifiers.SOFT_LANDING.combatSeam(level * 8).orElseThrow();
            assertEquals(0.12F * level, seam.value() / 25.0F, 1e-6F);
        }
    }

    /** One attribute keeps one modifier per id, so a shared id would make four pieces count once. */
    @Test
    void theAttributeIdIsDistinctPerPiece() {
        Set<ResourceLocation> ids = new HashSet<>();
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            attributes("vital", 1, slot).modifiers().forEach(entry -> ids.add(entry.modifier().id()));
        }
        assertEquals(4, ids.size(), ids.toString());
    }

    @Test
    void aShieldAndEveryToolRefuseThemAll() {
        for (ItemStack tool : List.of(new ItemStack(ForgeweaveItems.TOOL_SHIELD.get()),
                new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get()), new ItemStack(ForgeweaveItems.TOOL_BROADSWORD.get()),
                new ItemStack(ForgeweaveItems.TOOL_SHORTBOW.get()), new ItemStack(ForgeweaveItems.TOOL_ARROW.get()))) {
            assertEquals(Set.of(), TABLE.keySet().stream()
                    .filter(name -> ModifierApplication.acceptsToolShape(null, ForgeweaveModifiers.get(id(name)), tool))
                    .collect(Collectors.toSet()), tool.toString());
        }
    }

    /** A pufferfish is a fish for Fins too: the item it is put on decides. */
    @Test
    void theToolDecidesBetweenTwoRecipesForOneItem() {
        List<ModifierRecipe.Reagent> pufferfish =
                List.of(new ModifierRecipe.Reagent(Ingredient.of(Items.PUFFERFISH), 1));
        ModifierRecipe deepBreath = new ModifierRecipe(id("deep_breath"), pufferfish, 1, 3, List.of());
        ModifierRecipe fins = new ModifierRecipe(id("fins"), pufferfish, 2, 1, List.of());
        List<ItemStack> slots = List.of(new ItemStack(Items.PUFFERFISH, 2));
        for (List<ModifierRecipe> order : List.of(List.of(deepBreath, fins), List.of(fins, deepBreath))) {
            assertEquals(List.of(deepBreath), ModifierApplication.mostSpecific(order, slots, recipe -> recipe == deepBreath));
            assertEquals(List.of(fins), ModifierApplication.mostSpecific(order, slots, recipe -> recipe == fins));
        }
    }
}
