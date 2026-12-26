package dev.gkissel.forgeweave.gametest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.block.CraftingStationBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.compat.excessiveutilities.CountingIngots;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.CompatMaterialAvailability;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.CraftingStationMenu;
import dev.gkissel.forgeweave.menu.SideInventorySlots;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * The metals of Excessive Utilities and Extra Utilities: Reutilized (issue #1482): gone without either mod,
 * what their new traits do, and that the unstable ingot that explodes never counts as the one that doesn't.
 * {@code scripts/compat/packs/extra-utilities.txt} covers the rest with the real jars.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ExtraUtilitiesMaterialGameTests {
    private static final List<String> METALS =
            List.of("enchanted_metal", "demon_metal", "unstable", "evil_infused_iron", "bedrockium");
    private static final float BLOW = 10.0F;

    @GameTest(template = "empty")
    public static void theMetalsNeedOneOfTheirMods(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        for (String metal : METALS) {
            ResourceLocation id = CombatTraitGameTests.traitId(metal);
            boolean available = CompatMaterialAvailability.isAvailable(metal);
            helper.assertTrue(registries.registryOrThrow(Material.REGISTRY).containsKey(id) == available,
                    metal + " must be a material exactly when a mod supplies it");
            helper.assertTrue(registries.registryOrThrow(MeltingRecipe.REGISTRY).keySet().stream()
                    .anyMatch(row -> row.getPath().startsWith(metal)) == available, metal + "'s melting rows");
            helper.assertTrue(registries.registryOrThrow(CastingRecipe.REGISTRY).keySet().stream()
                    .anyMatch(row -> row.getPath().endsWith("_" + metal)) == available, metal + "'s casting rows");
        }
        helper.succeed();
    }

    /**
     * Excessive Utilities uses one item for both unstable ingots, and only its components tell them apart. The
     * shipped ingredient is read here with iron standing in for that item: a plain stack matches, and one
     * that carries anything of its own, as the counting one does, doesn't.
     */
    @GameTest(template = "empty")
    public static void onlyAnUnmarkedUnstableIngotCounts(GameTestHelper helper) throws IOException {
        JsonObject material = shipped("material/unstable");
        JsonObject melting = shipped("melting_recipe/unstable");
        for (JsonObject shape : List.of(material.getAsJsonObject("repair_item"), melting.getAsJsonObject("input"),
                material.getAsJsonArray("crafting_items").get(0).getAsJsonObject().getAsJsonObject("ingredient"))) {
            helper.assertValueEqual(shape.get("items").getAsString(), "excessive_utilities:unstable_ingot", "the item");
            shape.addProperty("items", "minecraft:iron_ingot");
            Ingredient ingredient = Ingredient.CODEC.parse(
                    helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE), shape).getOrThrow();
            ItemStack stable = new ItemStack(Items.IRON_INGOT);
            ItemStack counting = new ItemStack(Items.IRON_INGOT);
            counting.set(DataComponents.MAX_STACK_SIZE, 1);
            helper.assertTrue(ingredient.test(stable), "the stable ingot must match");
            helper.assertFalse(ingredient.test(counting), "the counting ingot must not match");
        }
        helper.succeed();
    }

    /**
     * The Crafting Station tells other mods what it crafted, once a craft and on the stack the player gets.
     * Excessive Utilities starts an unstable ingot's countdown from that event.
     */
    @GameTest(template = "empty")
    public static void theCraftingStationReportsEveryCraft(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CraftingStationMenu menu = station(helper, player);
        int[] crafts = {0};
        Consumer<PlayerEvent.ItemCraftedEvent> mark = event -> {
            if (event.getEntity() == player) {
                crafts[0]++;
                event.getCrafting().set(DataComponents.CUSTOM_NAME, Component.literal("1"));
            }
        };
        NeoForge.EVENT_BUS.addListener(mark);
        try {
            menu.getSlot(0).set(new ItemStack(Items.OAK_LOG, 2));
            menu.broadcastChanges();
            menu.clicked(CraftingStationMenu.OUTPUT_SLOT, 0, ClickType.PICKUP, player);
            helper.assertValueEqual(crafts[0], 1, "crafts reported by a click");
            helper.assertTrue(menu.getCarried().has(DataComponents.CUSTOM_NAME), "the picked up planks must carry the mark");
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(CraftingStationMenu.OUTPUT_SLOT, 0, ClickType.QUICK_MOVE, player);
            helper.assertValueEqual(crafts[0], 2, "crafts reported after a shift-click");
            helper.assertTrue(player.getInventory().items.stream()
                    .anyMatch(stack -> stack.is(Items.OAK_PLANKS) && stack.getCount() == 4 && stack.has(DataComponents.CUSTOM_NAME)),
                    "the moved planks must carry the mark");
            helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "two crafts take two logs");
        } finally {
            NeoForge.EVENT_BUS.unregister(mark);
        }
        helper.succeed();
    }

    /**
     * Runs only on a server that has Excessive Utilities: an unstable ingot made at the Crafting Station counts
     * down like one from a crafting table, and neither the grid nor the chest beside it stores one.
     */
    @GameTest(template = "empty")
    @SuppressWarnings("unchecked")
    public static void theCraftingStationDoesNotStoreACountingIngot(GameTestHelper helper) {
        var uses = (DataComponentType<Integer>) component("remaining_uses");
        var countdown = (DataComponentType<Integer>) component("countdown");
        if (uses == null || countdown == null) {
            helper.succeed();
            return;
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CraftingStationMenu menu = station(helper, player);
        player.containerMenu = menu;
        ItemStack sigil = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("excessive_utilities:division_sigil")));
        sigil.set(uses, 5);
        menu.getSlot(1).set(new ItemStack(Items.IRON_INGOT));
        menu.getSlot(4).set(sigil);
        menu.getSlot(7).set(new ItemStack(Items.DIAMOND));
        menu.broadcastChanges();
        menu.clicked(CraftingStationMenu.OUTPUT_SLOT, 0, ClickType.QUICK_MOVE, player);
        ItemStack ingot = player.getInventory().items.stream().filter(CountingIngots::isCounting).findFirst().orElse(ItemStack.EMPTY);
        helper.assertFalse(ingot.isEmpty(), "the station must craft an unstable ingot");
        helper.assertValueEqual(menu.getSlot(4).getItem().getOrDefault(uses, 0), 4, "charges left in the sigil");
        ingot.inventoryTick(helper.getLevel(), player, 0, false);
        helper.assertValueEqual(ingot.get(countdown), 199, "the countdown after one tick");
        helper.assertTrue(MeltingRecipe.find(helper.getLevel().registryAccess(), ingot).isEmpty(), "it must not melt");

        var side = SideInventorySlots.create(new ItemStackHandler(1), 1, 0, 0).getFirst();
        helper.assertFalse(side.mayPlace(ingot), "the chest beside the station must refuse it");
        ItemStack stable = new ItemStack(ingot.getItem());
        helper.assertTrue(side.mayPlace(stable), "the stable ingot may go anywhere");
        helper.assertValueEqual(MeltingRecipe.find(helper.getLevel().registryAccess(), stable).orElseThrow().amount(), 144,
                "mB from the stable ingot");

        player.getInventory().clearContent();
        menu.getSlot(0).set(ingot.copy());
        menu.getSlot(2).set(stable);
        menu.removed(player);
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && player.getInventory().contains(CountingIngots::isCounting),
                "closing the station must hand the counting ingot back");
        helper.assertFalse(menu.getSlot(2).getItem().isEmpty(), "everything else stays in the grid");
        helper.succeed();
    }

    private static DataComponentType<?> component(String path) {
        return BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath("excessive_utilities", path));
    }

    private static CraftingStationMenu station(GameTestHelper helper, Player player) {
        BlockPos pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, ForgeweaveBlocks.CRAFTING_STATION.get());
        CraftingStationBlockEntity station = helper.getBlockEntity(pos);
        return new CraftingStationMenu(0, player.getInventory(), station.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(pos)), null);
    }

    @GameTest(template = "empty")
    public static void tooHotToHoldBurnsBothSides(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = CombatTraitGameTests.tool(ForgeweaveItems.TOOL_BROADSWORD.get(),
                List.of(CombatTraitGameTests.traitId("too_hot_to_hold")), 3.0F);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        assertClose(helper, preHit(helper, player, sword, zombie, 5.0F), 8.0F, "damage to a zombie");
        assertClose(helper, burned(helper, player, sword, zombie, 20.0F), 1.0F, "damage to the wielder");
        helper.assertValueEqual(zombie.getRemainingFireTicks(), 60, "ticks the zombie burns");
        assertClose(helper, burned(helper, player, sword, zombie, 1.0F), 0.0F, "damage that would kill the wielder");
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200));
        assertClose(helper, burned(helper, player, sword, zombie, 20.0F), 0.0F, "damage under Fire Resistance");
        player.removeAllEffects();

        Blaze blaze = helper.spawnWithNoFreeWill(EntityType.BLAZE, new BlockPos(2, 2, 2));
        assertClose(helper, preHit(helper, player, sword, blaze, 5.0F), 5.0F, "damage to a blaze");
        assertClose(helper, burned(helper, player, sword, blaze, 20.0F), 0.0F, "damage to the wielder for hitting a blaze");
        zombie.discard();
        blaze.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tooHotToTouchBurnsTwoSecondsAPiece(GameTestHelper helper) {
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        DamageSource blow = helper.getLevel().damageSources().mobAttack(zombie);
        TraitPairingGameTests.lost(TraitPairingGameTests.wearing(helper, "too_hot_to_touch"), blow, BLOW);
        helper.assertValueEqual(zombie.getRemainingFireTicks(), 40, "ticks for one piece");
        zombie.clearFire();
        Player set = TraitPairingGameTests.wearingSet(helper, "too_hot_to_touch");
        TraitPairingGameTests.lost(set, blow, BLOW);
        helper.assertValueEqual(zombie.getRemainingFireTicks(), 160, "ticks for a full set");
        zombie.clearFire();
        set.getItemBySlot(EquipmentSlot.FEET).set(ForgeweaveDataComponents.BROKEN.get(), true);
        TraitPairingGameTests.lost(set, blow, BLOW);
        helper.assertValueEqual(zombie.getRemainingFireTicks(), 120, "ticks with the boots broken");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void unstableEdgeRollsFromTwoLessToEightMore(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = CombatTraitGameTests.tool(ForgeweaveItems.TOOL_BROADSWORD.get(),
                List.of(CombatTraitGameTests.traitId("unstable_edge")), 3.0F);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        float least = Float.MAX_VALUE;
        float most = 0.0F;
        for (int i = 0; i < 500; i++) {
            float dealt = preHit(helper, player, sword, zombie, BLOW);
            least = Math.min(least, dealt);
            most = Math.max(most, dealt);
        }
        assertClose(helper, least, 8.0F, "the weakest of 500 hits");
        assertClose(helper, most, 18.0F, "the strongest of 500 hits");
        helper.assertTrue(preHit(helper, player, sword, zombie, 0.5F) >= 0.0F, "a hit never deals less than nothing");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deadWeightProtectsAndSlowsPieceByPiece(GameTestHelper helper) {
        DamageSource blow = helper.getLevel().damageSources().generic();
        Player plain = TraitPairingGameTests.wearing(helper);
        Player one = TraitPairingGameTests.wearing(helper, "dead_weight");
        assertClose(helper, TraitPairingGameTests.lost(one, blow, BLOW) / TraitPairingGameTests.lost(plain, blow, BLOW),
                0.88F, "the share of a blow one piece lets through");
        assertClose(helper, speed(one) / speed(plain), 0.94F, "speed in one piece");
        Player bareSet = TraitPairingGameTests.wearingSet(helper);
        Player set = TraitPairingGameTests.wearingSet(helper, "dead_weight");
        assertClose(helper, TraitPairingGameTests.lost(set, blow, BLOW) / TraitPairingGameTests.lost(bareSet, blow, BLOW),
                0.52F, "the share of a blow a full set lets through");
        assertClose(helper, speed(set) / speed(bareSet), 0.76F, "speed in a full set");
        helper.succeed();
    }

    private static float speed(Player player) {
        return (float) player.getAttributeValue(Attributes.MOVEMENT_SPEED);
    }

    private static CombatHit hit(GameTestHelper helper, Player attacker, ItemStack weapon, LivingEntity target) {
        return new CombatHit(helper.getLevel(), weapon, attacker, target,
                helper.getLevel().damageSources().playerAttack(attacker));
    }

    private static float preHit(GameTestHelper helper, Player attacker, ItemStack weapon, LivingEntity target, float damage) {
        float result = damage;
        for (CombatSeam seam : CombatProviders.seams(weapon)) {
            result = seam.preHit(hit(helper, attacker, weapon, target), damage, result);
        }
        return result;
    }

    /** What one landed blow costs a wielder who starts at {@code health}. */
    private static float burned(GameTestHelper helper, Player attacker, ItemStack weapon, LivingEntity target, float health) {
        attacker.setHealth(health);
        attacker.invulnerableTime = 0;
        CombatTraitGameTests.onHit(helper, attacker, weapon, target);
        return health - attacker.getHealth();
    }

    private static void assertClose(GameTestHelper helper, float actual, float expected, String what) {
        helper.assertTrue(Math.abs(actual - expected) < 0.005F, what + " must be " + expected + ", not " + actual);
    }

    private static JsonObject shipped(String path) throws IOException {
        try (InputStream stream = ExtraUtilitiesMaterialGameTests.class.getResourceAsStream(
                "/data/forgeweave/forgeweave/" + path + ".json")) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private ExtraUtilitiesMaterialGameTests() {}
}
