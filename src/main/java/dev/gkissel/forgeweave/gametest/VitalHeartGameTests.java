package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierCost;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.VitalHearts;
import dev.gkissel.forgeweave.modifier.WornModifiers;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * Vital's levels 2 and 3 (issue #1500): the station's order, the health a player ends up with, and who drops
 * the hearts. Config values are global, so every test here sets and restores them inside one tick.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class VitalHeartGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos ARENA = new BlockPos(5, 2, 5);
    private static final List<ToolConstants.Entry> PIECES =
            List.of(ToolConstants.HELMET, ToolConstants.CHESTPLATE, ToolConstants.LEGGINGS, ToolConstants.BOOTS);
    private static final List<EquipmentSlot> SLOTS =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private static ItemStack bare(GameTestHelper helper, Player player, int piece) {
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(PIECES.get(piece)), List.of("iron", "iron"));
    }

    private static ItemStack vital(GameTestHelper helper, Player player, int piece, int level) {
        ItemStack stack = bare(helper, player, piece);
        for (Item reagent : List.of(Items.GOLDEN_APPLE, ForgeweaveItems.FERAL_HEART.get(),
                ForgeweaveItems.SOVEREIGN_HEART.get()).subList(0, level)) {
            stack = ArmorModifierGameTests.apply(helper, player, stack, new ItemStack(reagent));
        }
        return stack;
    }

    private static int level(ItemStack piece) {
        ModifierEntry entry = ForgeweaveModifiers.entry(piece, WornModifiers.VITAL_ID);
        return entry == null ? 0 : entry.level();
    }

    private static String refusal(GameTestHelper helper, Player player, ItemStack piece, Item reagent) {
        ToolStationMenu menu = ArmorModifierGameTests.load(helper, player, piece, new ItemStack(reagent));
        ArmorModifierGameTests.assertRefused(helper, menu, reagent + " on Vital " + level(piece));
        return menu.rejection().message().getString();
    }

    /** Sets {@code value} for {@code body} alone. */
    private static <T> void with(ModConfigSpec.ConfigValue<T> value, T now, Runnable body) {
        T before = value.get();
        value.set(now);
        try {
            body.run();
        } finally {
            value.set(before);
        }
    }

    @GameTest(template = "empty")
    public static void theStationTakesTheHeartsInOrder(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Item feral = ForgeweaveItems.FERAL_HEART.get();
        Item sovereign = ForgeweaveItems.SOVEREIGN_HEART.get();
        ItemStack piece = bare(helper, player, 1);
        refusal(helper, player, piece, feral);
        refusal(helper, player, piece, sovereign);

        piece = vital(helper, player, 1, 1);
        helper.assertValueEqual(level(piece), 1, "level after the golden apple");
        String again = refusal(helper, player, piece, Items.GOLDEN_APPLE);
        helper.assertTrue(again.contains("2"), "a second golden apple must name level 2, got: " + again);
        refusal(helper, player, piece, sovereign);

        piece = vital(helper, player, 1, 3);
        helper.assertValueEqual(level(piece), 3, "level after both hearts");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(piece), ForgeweaveModifiers.DEFAULT_SLOTS - 3, "free slots");
        for (Item reagent : List.of(Items.GOLDEN_APPLE, feral, sovereign)) {
            refusal(helper, player, piece, reagent);
        }
        helper.succeed();
    }

    /** All three in one craft, laid out backwards, and the planner's price for the same thing. */
    @GameTest(template = "empty")
    public static void oneCraftTakesAllThreeWhateverSlotTheyAreIn(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack piece = bare(helper, player, 1);
        var outcome = ModifierApplication.resolve(helper.getLevel().registryAccess(), piece,
                List.of(new ItemStack(ForgeweaveItems.SOVEREIGN_HEART.get()), new ItemStack(ForgeweaveItems.FERAL_HEART.get()),
                        new ItemStack(Items.GOLDEN_APPLE))).orElseThrow();
        helper.assertTrue(outcome.rejection() == null, "refused: " + outcome.rejection());
        helper.assertValueEqual(level(outcome.output()), 3, "level");
        helper.assertValueEqual(outcome.used(), List.of(1, 1, 1), "one of each spent");

        List<ModifierCost> steps = ModifierCost.steps(helper.getLevel().registryAccess(), WornModifiers.VITAL_ID, 0, 3);
        helper.assertValueEqual(steps.size(), 3, "steps in the planner");
        helper.assertValueEqual(ModifierCost.maxLevel(helper.getLevel().registryAccess(), WornModifiers.VITAL_ID), 3, "top level");
        helper.succeed();
    }

    /** 28, 36 and 44 max health, none of it handed out by putting the armor on or swapping it. */
    @GameTest(template = "empty")
    public static void aFullSetAddsFourHeartsALevelAndSwappingHealsNothing(GameTestHelper helper) {
        for (int level = 1; level <= 3; level++) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            for (int i = 0; i < 4; i++) {
                player.setItemSlot(SLOTS.get(i), vital(helper, player, i, level));
            }
            player.tick();
            helper.assertValueEqual(player.getMaxHealth(), 20.0F + 8.0F * level, "max health at level " + level);
            helper.assertValueEqual(player.getHealth(), 20.0F, "health after putting it on");

            player.setHealth(player.getMaxHealth());
            ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
            for (int swap = 0; swap < 3; swap++) {
                player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                player.tick();
                player.setItemSlot(EquipmentSlot.CHEST, chestplate);
                player.tick();
                helper.assertValueEqual(player.getHealth(), 20.0F + 6.0F * level, "health after swap " + swap);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fortyFourHealthSurvivesARelog(GameTestHelper helper) {
        ServerPlayer before = helper.makeMockServerPlayerInLevel();
        before.setGameMode(GameType.SURVIVAL);
        for (int i = 0; i < 4; i++) {
            before.setItemSlot(SLOTS.get(i), vital(helper, before, i, 3));
        }
        before.doTick();
        before.setHealth(43.0F);
        WornModifiers.onLoggedOut(new PlayerEvent.PlayerLoggedOutEvent(before));
        ServerPlayer relogged = helper.makeMockServerPlayerInLevel();
        relogged.load(before.saveWithoutId(new CompoundTag()));
        WornModifiers.onLoggedIn(new PlayerEvent.PlayerLoggedInEvent(relogged));
        relogged.doTick();
        helper.assertValueEqual(relogged.getHealth(), 43.0F, "health after a relog");
        helper.succeed();
    }

    /** The server's number reaches armor that already exists. */
    @GameTest(template = "empty")
    public static void theConfigSetsTheHealthPerLevel(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack helmet = vital(helper, player, 0, 3);
        with(ForgeweaveConfig.VITAL_HEALTH_PER_LEVEL, 1.0D, () -> {
            player.setItemSlot(EquipmentSlot.HEAD, helmet);
            player.tick();
            helper.assertValueEqual(player.getMaxHealth(), 23.0F, "max health at 1 a level");
        });
        helper.succeed();
    }

    // ---------------------------------------------------------------- drops

    /** Kills a fresh {@code type} through its own death code and counts the hearts that fall. */
    private static int hearts(GameTestHelper helper, EntityType<?> type, VitalHearts heart, DamageSource source) {
        ServerLevel level = helper.getLevel();
        LivingEntity victim = (LivingEntity) type.create(level);
        victim.moveTo(helper.absoluteVec(ARENA.getCenter()));
        level.addFreshEntity(victim);
        if (victim instanceof EnderDragon dragon) {
            dragon.hurt(dragon.head, source, 10_000.0F);
        } else {
            victim.hurt(source, 10_000.0F);
        }
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, victim.getBoundingBox().inflate(4.0D));
        int found = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(heart.item()))
                .mapToInt(ItemStack::getCount).sum();
        drops.forEach(Entity::discard);
        victim.discard();
        return found;
    }

    private static final List<EntityType<?>> STRONG = List.of(EntityType.WITHER_SKELETON, EntityType.PIGLIN_BRUTE,
            EntityType.RAVAGER, EntityType.EVOKER, EntityType.ELDER_GUARDIAN, EntityType.BREEZE);
    private static final List<EntityType<?>> BOSSES = List.of(EntityType.WITHER, EntityType.ENDER_DRAGON, EntityType.WARDEN);

    @GameTest(template = "empty")
    public static void everyBossDropsOneHeartForAPlayer(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        DamageSource blow = helper.getLevel().damageSources().playerAttack(player);
        for (EntityType<?> boss : BOSSES) {
            helper.assertTrue(boss.is(VitalHearts.SOVEREIGN.droppedBy()), boss + " must be in the tag");
            helper.assertValueEqual(hearts(helper, boss, VitalHearts.SOVEREIGN, blow), 1, "Sovereign Hearts from " + boss);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everyStrongMobCanDropOneAndOthersCannot(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        DamageSource blow = helper.getLevel().damageSources().playerAttack(player);
        with(ForgeweaveConfig.FERAL_HEART_CHANCE, 1.0D, () -> {
            for (EntityType<?> mob : STRONG) {
                helper.assertValueEqual(hearts(helper, mob, VitalHearts.FERAL, blow), 1, "Feral Hearts from " + mob);
            }
            for (EntityType<?> mob : List.of(EntityType.SKELETON, EntityType.ZOMBIE, EntityType.ENDERMAN)) {
                helper.assertValueEqual(hearts(helper, mob, VitalHearts.FERAL, blow), 0, "Feral Hearts from " + mob);
            }
        });
        helper.succeed();
    }

    /** No player within 5 seconds, or only a machine acting as one: no heart. */
    @GameTest(template = "empty")
    public static void aDeathWithoutARealPlayerDropsNone(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Consumer<DamageSource> none = source -> helper.assertValueEqual(
                hearts(helper, EntityType.WITHER, VitalHearts.SOVEREIGN, source), 0, "hearts from " + source);
        none.accept(level.damageSources().fellOutOfWorld());
        none.accept(level.damageSources().playerAttack(FakePlayerFactory.getMinecraft(level)));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lootingRaisesTheFeralChanceAlone(GameTestHelper helper) {
        for (int looting = 0; looting <= 3; looting++) {
            near(helper, VitalHearts.FERAL.chance(looting), 0.04D + 0.01D * looting);
            near(helper, VitalHearts.SOVEREIGN.chance(looting), 1.0D);
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        sword.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.LOOTING), 3);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);
        DamageSource blow = helper.getLevel().damageSources().playerAttack(player);
        // No base chance and a third per level: Looting III is certain, no Looting is impossible.
        with(ForgeweaveConfig.FERAL_HEART_CHANCE, 0.0D, () -> with(ForgeweaveConfig.FERAL_HEART_LOOTING_BONUS, 0.34D, () -> {
            helper.assertValueEqual(hearts(helper, EntityType.WITHER_SKELETON, VitalHearts.FERAL, blow), 1, "with Looting III");
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            helper.assertValueEqual(hearts(helper, EntityType.WITHER_SKELETON, VitalHearts.FERAL, blow), 0, "without");
        }));
        helper.succeed();
    }

    private static void near(GameTestHelper helper, double actual, double expected) {
        helper.assertTrue(Math.abs(actual - expected) < 1.0e-9D, "expected " + expected + ", got " + actual);
    }

    // ---------------------------------------------------------------- switched off

    /** Under classic, or with {@code vitalHearts} off, no heart drops, shows or applies; a level 3 piece keeps its health. */
    @GameTest(template = "empty")
    public static void classicAndTheOptionTurnTheHeartsOff(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        DamageSource blow = helper.getLevel().damageSources().playerAttack(player);
        ItemStack one = vital(helper, player, 0, 1);
        ItemStack three = vital(helper, player, 0, 3);
        Runnable off = () -> {
            helper.assertValueEqual(hearts(helper, EntityType.WITHER, VitalHearts.SOVEREIGN, blow), 0, "hearts while off");
            helper.assertTrue(VitalHearts.obtainable().isEmpty(), "no information page");
            for (VitalHearts heart : VitalHearts.values()) {
                helper.assertFalse(ContentFamilies.itemEnabled(heart.item()), heart + " must be hidden");
                helper.assertFalse(RecipeViewerContent.build(helper.getLevel().registryAccess()).modifierApplication().stream()
                        .anyMatch(recipe -> recipe.matches(new ItemStack(heart.item()))), heart + " must have no recipe page");
            }
            ToolStationMenu menu = ArmorModifierGameTests.load(helper, player, one, new ItemStack(ForgeweaveItems.FERAL_HEART.get()));
            helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(), "the station must not take a heart");
            player.setItemSlot(EquipmentSlot.HEAD, three);
            player.tick();
            helper.assertValueEqual(player.getMaxHealth(), 26.0F, "a level 3 helmet still works");
        };
        with(ForgeweaveConfig.VITAL_HEARTS, false, off);
        with(ForgeweaveConfig.CLASSIC, true, off);
        helper.assertValueEqual(VitalHearts.obtainable().size(), 2, "both are back");
        helper.succeed();
    }
}
