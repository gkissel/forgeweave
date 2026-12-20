package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import net.neoforged.neoforge.common.ItemAbilities;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.GlaiveItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * The glaive (issue #1261): its numbers, its reach, and the vanilla sweep it widens.
 *
 * <p>The sweep tests swing through {@link Player#attack} and not {@code target.hurt(...)}, because
 * the sweep is vanilla's and lives in that method. Every glaive here comes out of a real Tool Station
 * with a stone blade, whose 3 attack makes the hit 1 + (3 + 1) x 0.8 = 4.2.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class GlaiveGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final float HIT = 4.2F;
    private static final float SWEEP = 1.0F + 0.4F * HIT;
    /** Where the sweep tests' player stands, with the struck pig {@value #TARGET_DISTANCE} blocks ahead. */
    private static final Vec3 STAND = new Vec3(4.5, 2, 1.5);
    private static final double TARGET_DISTANCE = 3.5;

    @GameTest(template = "empty")
    public static void theStationAssemblesAGlaiveWithItsNumbers(GameTestHelper helper) {
        ItemStack glaive = glaive(helper, helper.makeMockPlayer(GameType.SURVIVAL));

        assertModifier(helper, glaive, Attributes.ATTACK_DAMAGE, HIT - 1.0);
        assertModifier(helper, glaive, Attributes.ATTACK_SPEED, 1.3 - 4.0);
        assertModifier(helper, glaive, Attributes.ENTITY_INTERACTION_RANGE, 1.5);
        assertModifier(helper, glaive, Attributes.SWEEPING_DAMAGE_RATIO, 0.4);
        helper.succeed();
    }

    /** Server-side reach is the attribute: 4.5 blocks in the main hand, 3 in the off hand or Broken. */
    @GameTest(template = "empty")
    public static void reachNeedsAWorkingGlaiveInTheMainHand(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(helper.absoluteVec(STAND));
        Mob pig = pig(helper, STAND.add(0, 0, 4.5));
        ItemStack glaive = glaive(helper, player);

        hold(player, EquipmentSlot.OFFHAND, glaive);
        helper.assertTrue(player.entityInteractionRange() == 3.0, "an offhand glaive must add no reach");
        helper.assertFalse(player.isWithinEntityInteractionRange(pig, 0.0), "the pig must be out of a bare hand's reach");
        player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);

        hold(player, EquipmentSlot.MAINHAND, glaive);
        helper.assertTrue(player.entityInteractionRange() == 4.5,
                "expected 4.5 blocks of reach, got " + player.entityInteractionRange());
        helper.assertTrue(player.isWithinEntityInteractionRange(pig, 0.0), "the glaive must reach the pig");
        pig.discard();

        ItemStack broken = glaive.copy();
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertTrue(broken.getAttributeModifiers().modifiers().isEmpty(),
                "a Broken glaive must carry no damage, reach or sweep");
        helper.assertFalse(broken.canPerformAction(ItemAbilities.SWORD_SWEEP), "a Broken glaive must not sweep");
        helper.succeed();
    }

    /** Wearing one out leaves a Broken glaive in hand, never an empty one. */
    @GameTest(template = "empty")
    public static void aWornOutGlaiveBreaksButStays(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack glaive = glaive(helper, player);
        player.setItemSlot(EquipmentSlot.MAINHAND, glaive);

        glaive.hurtAndBreak(glaive.getMaxDamage() * 2, player, EquipmentSlot.MAINHAND);

        helper.assertTrue(player.getMainHandItem().is(ForgeweaveItems.TOOL_GLAIVE.get()), "the glaive was destroyed");
        helper.assertTrue(ToolItem.isBroken(player.getMainHandItem()), "the glaive should be Broken");
        helper.succeed();
    }

    /**
     * One full-charge swing at a pig 3.5 blocks away. The pig 2.5 blocks to its side is outside
     * vanilla's own sweep box and range, and the one 4 blocks to its side is outside the glaive's.
     * Each struck pig takes its damage, its traits and its XP ledger entry once, and the swing pays
     * for one hit.
     */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void aChargedSwingSweepsWideAndPaysOnce(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack glaive = glaive(helper, player);
        glaive.set(ForgeweaveDataComponents.TRAITS.get(), Stream.concat(
                glaive.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.<Identifier>of()).stream(),
                Stream.of(CombatTraitGameTests.traitId("freezing"))).toList());
        stand(helper, player, glaive);

        Mob struck = pig(helper, STAND.add(0, 0, TARGET_DISTANCE));
        Mob side = pig(helper, STAND.add(2.5, 0, TARGET_DISTANCE));
        Mob far = pig(helper, STAND.add(4.0, 0, TARGET_DISTANCE));

        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, struck, side, far))
                .thenExecute(() -> {
                    charge(player);
                    player.attack(struck);

                    assertHealthLost(helper, struck, HIT, "the struck pig");
                    assertHealthLost(helper, side, SWEEP, "the pig 2.5 blocks to the side");
                    assertHealthLost(helper, far, 0.0F, "the pig 4 blocks to the side");
                    helper.assertTrue(glaive.getDamageValue() == 1,
                            "the swing should cost 1 durability, it cost " + glaive.getDamageValue());

                    UUID tool = glaive.get(ForgeweaveDataComponents.TOOL_ID.get());
                    for (Mob pig : List.of(struck, side)) {
                        MobEffectInstance slow = pig.getEffect(MobEffects.SLOWNESS);
                        helper.assertTrue(slow != null && slow.getAmplifier() == 0,
                                "freezing should have fired exactly once, got " + slow);
                        float banked = pig.getData(ForgeweaveAttachments.DAMAGE_XP).damage(player.getUUID(), tool);
                        helper.assertTrue(Math.abs(banked - (pig.getMaxHealth() - pig.getHealth())) < 0.001F,
                                "the ledger should hold the damage dealt once, got " + banked);
                    }
                    discard(struck, side, far);
                })
                .thenSucceed();
    }

    /** Vanilla's own conditions hold: an uncharged swing and a sprinting one both hit one target. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void unchargedAndSprintingSwingsDoNotSweep(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        stand(helper, player, glaive(helper, player));
        Mob struck = pig(helper, STAND.add(0, 0, TARGET_DISTANCE));
        Mob side = pig(helper, STAND.add(1.2, 0, TARGET_DISTANCE));

        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, struck, side))
                .thenExecute(() -> {
                    player.resetAttackStrengthTicker();
                    helper.assertTrue(player.getAttackStrengthScale(0.5F) < 0.9F, "the swing must be uncharged");
                    player.attack(struck);
                    helper.assertTrue(struck.getHealth() < struck.getMaxHealth(), "the weak hit must still land");
                    assertHealthLost(helper, side, 0.0F, "a bystander of an uncharged swing");

                    struck.damageCooldownTime = 0;
                    charge(player);
                    player.setSprinting(true);
                    player.attack(struck);
                    assertHealthLost(helper, side, 0.0F, "a bystander of a sprinting swing");
                    discard(struck, side);
                })
                .thenSucceed();
    }

    /** Vanilla's target rules: a villager is hit like any mob, a teammate is skipped. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void theSweepHitsVillagersAndSkipsTeammates(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        stand(helper, player, glaive(helper, player));
        Mob struck = pig(helper, STAND.add(0, 0, TARGET_DISTANCE));
        Mob villager = still(helper, EntityTypes.VILLAGER, STAND.add(1.5, 0, TARGET_DISTANCE));
        Mob teammate = pig(helper, STAND.add(-1.5, 0, TARGET_DISTANCE));

        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, struck, villager, teammate))
                .thenExecute(() -> {
                    Scoreboard scoreboard = helper.getLevel().getScoreboard();
                    PlayerTeam team = scoreboard.addPlayerTeam("glaive_sweep");
                    try {
                        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
                        scoreboard.addPlayerToTeam(teammate.getScoreboardName(), team);
                        charge(player);
                        player.attack(struck);
                    } finally {
                        scoreboard.removePlayerTeam(team);
                    }
                    assertHealthLost(helper, villager, SWEEP, "the villager");
                    assertHealthLost(helper, teammate, 0.0F, "the teammate");
                    discard(struck, villager, teammate);
                })
                .thenSucceed();
    }

    /** A kill pays the glaive its XP, through the same ledger every other weapon uses. */
    @GameTest(template = "empty")
    public static void aKillGrantsXp(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack glaive = glaive(helper, player);
        stand(helper, player, glaive);
        Mob pig = pig(helper, STAND.add(0, 0, 2));
        pig.setHealth(1.0F);

        charge(player);
        player.attack(pig);

        helper.assertTrue(pig.isDeadOrDying(), "the pig should have died");
        helper.assertTrue(ToolLevel.of(glaive).xp() > 0, "the kill should have paid the glaive XP");
        pig.discard();
        helper.succeed();
    }

    /** Sharpness raises the hit, and Far Reach adds to the glaive's own reach instead of replacing it. */
    @GameTest(template = "empty")
    public static void modifiersStackOnTheGlaive(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        ItemStack glaive = glaive(helper, player);

        ItemStack sharp = ModifierApplication.applyLevel(registries, glaive, id("sharpness"), 72).output();
        helper.assertFalse(sharp.isEmpty(), "the glaive must accept sharpness");
        helper.assertTrue(amount(sharp, Attributes.ATTACK_DAMAGE) > HIT - 1.0, "sharpness must raise the hit");

        ItemStack reaching = ModifierApplication.applyLevel(registries, glaive, id("far_reach"), 1).output();
        helper.assertFalse(reaching.isEmpty(), "the glaive must accept Far Reach");
        hold(player, EquipmentSlot.MAINHAND, reaching);
        helper.assertTrue(player.entityInteractionRange() == 3.0 + GlaiveItem.REACH_BONUS + 1.0,
                "expected Far Reach on top of the glaive's reach, got " + player.entityInteractionRange());

        helper.assertFalse(ModifierApplication.acceptsToolShape(registries, ForgeweaveModifiers.get(id("blasting")), glaive),
                "a harvest-only modifier must refuse the glaive");
        helper.succeed();
    }

    /** Swapping the blade at the station gives exactly what building with that blade gives. */
    @GameTest(template = "empty")
    public static void swappingTheBladeRebuildsTheGlaive(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack glaive = glaive(helper, player);
        glaive.setDamageValue(10);
        ItemStack expected = ToolAssemblyRecipes.assemble(helper.getLevel().registryAccess(),
                ToolAssembly.entryOf(ToolConstants.GLAIVE), List.of(id("wood"), id("iron"), id("wood"))).orElseThrow();

        helper.setBlock(STATION, ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity station = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        station.container().clearContent();
        station.container().setItem(ToolStationMenu.HEAD_SLOT, glaive);
        station.container().setItem(ToolStationMenu.BINDING_SLOT,
                ToolAssembly.part(ForgeweaveItems.PART_GLAIVE_BLADE.get(), "iron"));
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, station);
        menu.broadcastChanges();
        ItemStack swapped = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();

        helper.assertTrue(swapped.is(ForgeweaveItems.TOOL_GLAIVE.get()), "the station should offer the swapped glaive");
        helper.assertTrue(expected.get(ForgeweaveDataComponents.TOOL_STATS.get())
                .equals(swapped.get(ForgeweaveDataComponents.TOOL_STATS.get())), "the stats must match a fresh build");
        helper.assertTrue(swapped.getDamageValue() == 10, "the damage taken must carry over");
        assertModifier(helper, swapped, Attributes.ENTITY_INTERACTION_RANGE, 1.5);
        helper.succeed();
    }

    /** A mob has no reach or sweep attribute to change. It hits for the glaive's damage and no more. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void aMobHitsWithItsGlaive(GameTestHelper helper) {
        ItemStack glaive = glaive(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        Zombie zombie = (Zombie) still(helper, EntityTypes.ZOMBIE, STAND);
        hold(zombie, EquipmentSlot.MAINHAND, glaive);
        Mob struck = pig(helper, STAND.add(0, 0, 1.5));
        Mob side = pig(helper, STAND.add(1.2, 0, 1.5));

        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, zombie, struck, side))
                .thenExecute(() -> {
                    zombie.doHurtTarget(helper.getLevel(), struck);
                    helper.assertTrue(struck.getHealth() < struck.getMaxHealth(), "the zombie's hit must land");
                    assertHealthLost(helper, side, 0.0F, "a bystander of the zombie's hit");
                    discard(zombie, struck, side);
                })
                .thenSucceed();
    }

    /** A glaive whose blade material a datapack removed still renders its tooltip and can be held. */
    @GameTest(template = "empty")
    public static void anUnknownBladeMaterialIsHarmless(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack glaive = glaive(helper, player);
        glaive.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(), ToolMaterials.of(ToolConstants.GLAIVE.parts(),
                List.of(id("wood"), id("no_such_material"), id("wood"))));

        hold(player, EquipmentSlot.MAINHAND, glaive);
        helper.assertFalse(glaive.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), player,
                TooltipFlag.NORMAL).isEmpty(), "the tooltip must still build");
        assertModifier(helper, glaive, Attributes.ENTITY_INTERACTION_RANGE, 1.5);
        helper.succeed();
    }

    /** {@code meleeWeapons = false} takes the blade, its pattern and its casts, but not the shared rod. */
    @GameTest(template = "empty")
    public static void theMeleeToggleCoversTheGlaive(GameTestHelper helper) {
        ForgeweaveConfig.MELEE_WEAPONS.set(false);
        try {
            for (Item item : List.of(ForgeweaveItems.TOOL_GLAIVE.get(), ForgeweaveItems.PART_GLAIVE_BLADE.get(),
                    ForgeweaveItems.PATTERN_GLAIVE_BLADE.get(), ForgeweaveItems.CAST_GLAIVE_BLADE.get(),
                    ForgeweaveItems.CLAY_CASTS.get("cast_glaive_blade").get())) {
                helper.assertFalse(ContentFamilies.itemEnabled(item), item + " must follow meleeWeapons");
            }
            helper.assertTrue(ContentFamilies.itemEnabled(ForgeweaveItems.PART_TOUGH_TOOL_ROD.get()),
                    "the tough tool rod is shared with the harvest tools");
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static ItemStack glaive(GameTestHelper helper, Player player) {
        return ToolAssembly.assemble(helper, player, STATION, ToolAssembly.entryOf(ToolConstants.GLAIVE),
                List.of("wood", "stone", "wood"));
    }

    private static void stand(GameTestHelper helper, Player player, ItemStack glaive) {
        player.snapTo(helper.absoluteVec(STAND));
        player.setOnGround(true);
        hold(player, EquipmentSlot.MAINHAND, glaive);
    }

    /** Puts the stack in hand and applies its modifiers, which a mock player never ticks to do itself. */
    private static void hold(LivingEntity entity, EquipmentSlot slot, ItemStack stack) {
        entity.setItemSlot(slot, stack);
        stack.forEachModifier(slot, (attribute, modifier) -> {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null) {
                instance.addOrUpdateTransientModifier(modifier);
            }
        });
    }

    /** A mock player's cooldown never ticks, so make it short enough that every swing is charged. */
    private static void charge(Player player) {
        player.getAttribute(Attributes.ATTACK_SPEED).addOrUpdateTransientModifier(
                new AttributeModifier(id("test_charge"), 1000.0, AttributeModifier.Operation.ADD_VALUE));
    }

    private static Mob pig(GameTestHelper helper, Vec3 pos) {
        return still(helper, EntityTypes.PIG, pos);
    }

    private static <T extends Mob> Mob still(GameTestHelper helper, EntityType<T> type, Vec3 pos) {
        T mob = helper.spawn(type, pos);
        mob.setNoGravity(true);
        mob.setNoAi(true);
        return mob;
    }

    private static void discard(Entity... entities) {
        for (Entity entity : entities) {
            entity.discard();
        }
    }

    private static void assertHealthLost(GameTestHelper helper, LivingEntity entity, float expected, String who) {
        float lost = entity.getMaxHealth() - entity.getHealth();
        helper.assertTrue(Math.abs(lost - expected) < 0.001F,
                "expected " + who + " to lose " + expected + " health, it lost " + lost);
    }

    private static double amount(ItemStack stack, Holder<Attribute> attribute) {
        return stack.getAttributeModifiers().modifiers().stream()
                .filter(entry -> entry.attribute().equals(attribute))
                .mapToDouble(entry -> entry.modifier().amount())
                .sum();
    }

    private static void assertModifier(GameTestHelper helper, ItemStack stack, Holder<Attribute> attribute,
            double expected) {
        double actual = amount(stack, attribute);
        helper.assertTrue(Math.abs(actual - expected) < 0.001,
                "expected " + attribute.getRegisteredName() + " " + expected + ", got " + actual);
    }
}
