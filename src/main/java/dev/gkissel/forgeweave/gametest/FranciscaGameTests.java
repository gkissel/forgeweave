package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.entity.FranciscaEntity;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * Issue #1499's throwing axe: how many it holds, its throw and its hit, and that a hit leaves it lying there
 * to be picked up. What it shares with the kunai is in {@link KunaiGameTests}.
 *
 * <p>Nobody ticks a mock player the way a client would, so a test calls {@code playerTouch} itself. Damage is
 * read off an iron golem, 100 health and no armor.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class FranciscaGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos TARGET = new BlockPos(3, 2, 6);
    private static final float TOLERANCE = 0.01F;
    /** An iron throw: 4 x 2 + 6. */
    private static final float IRON_HIT = 14.0F;
    /** An iron one's durability, and what one of its three throws costs. */
    private static final int IRON_DURABILITY = 233;
    private static final int IRON_THROW = 77;

    // ------------------------------------------------------------------------------- the tool

    /** Only at the Tool Forge, with 14 attack for the throw, none in the hand and no use on wood. */
    @GameTest(template = "empty")
    public static void anIronThrowingAxesNumbers(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_FRANCISCA.get()), List.of("iron", "iron")).isEmpty(),
                "the Tool Station must refuse a throwing axe");
        ItemStack axe = axe(helper, player, "iron");
        helper.assertTrue(axe.is(ForgeweaveItems.TOOL_FRANCISCA.get()), "the Tool Forge must build one, got " + axe);
        AmmoToolItem item = (AmmoToolItem) axe.getItem();
        near(helper, IRON_HIT, item.attackDamage(axe), "attack");
        helper.assertValueEqual(axe.getMaxDamage(), IRON_DURABILITY, "durability");
        helper.assertTrue(item.getDefaultAttributeModifiers(axe) == ItemAttributeModifiers.EMPTY, "it has no attack in the hand");
        helper.assertTrue(!axe.canPerformAction(ItemAbilities.AXE_STRIP) && !axe.canPerformAction(ItemAbilities.AXE_DIG)
                && !axe.isCorrectToolForDrops(Blocks.OAK_LOG.defaultBlockState()), "it must be no axe to a tree");
        helper.succeed();
    }

    /** 1 per 75 durability, never fewer than 2 and never more than 5, and every one of them can be thrown. */
    @GameTest(template = "empty")
    public static void itHoldsTwoToFive(GameTestHelper helper) {
        ServerPlayer player = holder(helper, "iron");
        for (var expected : List.of(new Holds("wood", 2), new Holds("stone", 2), new Holds("iron", 3), new Holds("bone", 3),
                new Holds("manyullyn", 5), new Holds("netherite", 5))) {
            ItemStack axe = axe(helper, player, expected.material());
            helper.assertValueEqual(AmmoToolItem.maxAmmo(axe), expected.axes(), "axes in " + expected.material());
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            for (int left = expected.axes() - 1; left >= 0; left--) {
                throwIt(helper, player).discard();
                helper.assertValueEqual(AmmoToolItem.currentAmmo(axe), left, expected.material() + " axes left");
            }
            helper.assertTrue(ToolItem.isBroken(axe), "with none left it must be empty");
        }
        helper.succeed();
    }

    private record Holds(String material, int axes) {}

    // ------------------------------------------------------------------------------- the throw

    /** 30 ticks to aim, 32 blocks per second, and 14 ticks before the next one. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aThrowIsSlow(GameTestHelper helper) {
        ServerPlayer player = holder(helper, "iron");
        ItemStack held = player.getMainHandItem();
        helper.assertValueEqual(ForgeweaveInnates.FRANCISCA_THROW.windUpTicks(), 30, "ticks to aim");
        FranciscaEntity thrown = throwIt(helper, player);
        near(helper, 1.6, thrown.getDeltaMovement().length(), "speed");
        helper.assertValueEqual(held.getDamageValue(), IRON_THROW, "durability used by a throw");
        for (int tick = 0; tick < 13; tick++) {
            player.getCooldowns().tick();
        }
        helper.assertTrue(player.getCooldowns().isOnCooldown(held.getItem()), "13 ticks later it must still be resting");
        player.getCooldowns().tick();
        helper.assertFalse(player.getCooldowns().isOnCooldown(held.getItem()), "14 ticks later it must be ready");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- the hit

    /** 21 to a target at full health and 14 to one that is not, from any side. */
    @GameTest(template = "empty")
    public static void theFirstBlowIsTheBigOne(GameTestHelper helper) {
        ServerPlayer player = holder(helper, "iron");
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET);
        near(helper, IRON_HIT * 1.5, hit(throwIt(helper, player), golem), "at full health");
        near(helper, IRON_HIT, hit(throwIt(helper, player), golem), "at " + golem.getHealth() + " health");
        golem.setHealth(golem.getMaxHealth());
        near(helper, IRON_HIT * 1.5, hit(throwIt(helper, player), golem), "at full health again, with the last one");
        helper.succeed();
    }

    /** A hit leaves it lying there. It hurts nobody else, not after a reload either, and goes back once. */
    @GameTest(template = "empty")
    public static void aHitDoesNotUseItUp(GameTestHelper helper) {
        ServerPlayer player = holder(helper, "iron");
        ItemStack held = player.getMainHandItem();
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET);
        IronGolem other = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET.above());
        FranciscaEntity thrown = throwIt(helper, player);
        helper.assertTrue(thrown.canHitEntity(golem), "in flight it can hit");
        hit(thrown, golem);
        helper.assertTrue(!thrown.isRemoved() && !thrown.canHitEntity(other), "after a hit it must drop and hurt nobody else");
        CompoundTag tag = thrown.saveWithoutId(new CompoundTag());
        FranciscaEntity loaded = ForgeweaveEntities.FRANCISCA.get().create(helper.getLevel());
        loaded.load(tag);
        helper.assertFalse(loaded.canHitEntity(other), "nor after a reload");
        land(thrown).playerTouch(player);
        helper.assertTrue(thrown.isRemoved() && held.getDamageValue() == 0, "it must go back, got damage " + held.getDamageValue());
        helper.succeed();
    }

    /** The kill pays its XP to the axe that was thrown. */
    @GameTest(template = "empty")
    public static void aKillEarnsItsXp(GameTestHelper helper) {
        ServerPlayer player = holder(helper, "iron");
        ItemStack held = player.getMainHandItem();
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, TARGET);
        FranciscaEntity thrown = throwIt(helper, player);
        player.getInventory().setItem(20, held);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        hit(thrown, pig);
        helper.assertTrue(pig.isDeadOrDying(), "the throw must kill the pig");
        helper.assertTrue(ToolLevel.of(held).xp() > 0, "XP on the axe");
        List<ItemStack> weapons = CombatSeams.killWeapons(pig, player);
        helper.assertTrue(weapons.size() == 1 && weapons.getFirst() == held, "the axe must be the weapon that killed it, got " + weapons);
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- back into the tool

    /** All of them thrown and picked up again leave it as it was, but for the odd points an empty one had left. */
    @GameTest(template = "empty")
    public static void allOfThemComeBack(GameTestHelper helper) {
        ServerPlayer player = holder(helper, "iron");
        ItemStack held = player.getMainHandItem();
        List<FranciscaEntity> thrown = List.of(throwIt(helper, player), throwIt(helper, player), throwIt(helper, player));
        helper.assertTrue(ToolItem.isBroken(held), "three throws must empty it");
        thrown.forEach(one -> land(one).playerTouch(player));
        helper.assertValueEqual(AmmoToolItem.currentAmmo(held), 3, "axes after picking them all up");
        helper.assertValueEqual(held.getDamageValue(), IRON_DURABILITY - 3 * IRON_THROW, "damage left");
        FranciscaEntity spare = throwIt(helper, player);
        held.setDamageValue(IRON_DURABILITY - 3 * IRON_THROW);
        land(spare).playerTouch(player);
        helper.assertFalse(spare.isRemoved(), "one that holds all its axes must leave a spare where it is");
        helper.succeed();
    }

    /** A tool that changed its durability meanwhile gets the points the throw cost, not a share of the new total. */
    @GameTest(template = "empty")
    public static void itGivesBackPointsAndNotShares(GameTestHelper helper) {
        ServerPlayer player = holder(helper, "iron");
        ItemStack held = player.getMainHandItem();
        FranciscaEntity thrown = throwIt(helper, player);
        held.set(DataComponents.MAX_DAMAGE, 1000);
        held.setDamageValue(500);
        land(thrown).playerTouch(player);
        helper.assertValueEqual(held.getDamageValue(), 500 - IRON_THROW, "damage after picking it up");
        helper.succeed();
    }

    /** It lies there for five minutes. */
    @GameTest(template = "empty")
    public static void itLiesThereForFiveMinutes(GameTestHelper helper) {
        FranciscaEntity thrown = land(throwIt(helper, holder(helper, "iron")));
        for (int tick = 0; tick < 5999; tick++) {
            thrown.tickDespawn();
        }
        helper.assertFalse(thrown.isRemoved(), "it must still be there just before five minutes are over");
        thrown.tickDespawn();
        helper.assertTrue(thrown.isRemoved(), "and then be gone");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- helpers

    private static ItemStack axe(GameTestHelper helper, Player player, String material) {
        return ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_FRANCISCA.get()), List.of(material, material));
    }

    private static ServerPlayer holder(GameTestHelper helper, String material) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.moveTo(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)), 0.0F, 0.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe(helper, player, material));
        return player;
    }

    /** Aims for just long enough and lets go. */
    private static FranciscaEntity throwIt(GameTestHelper helper, ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        List<FranciscaEntity> thrown = SpawnCapture.spawnedDuring(helper, FranciscaEntity.class,
                helper.getBounds().inflate(20.0), () -> {
                    held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
                    held.releaseUsing(helper.getLevel(), player,
                            held.getUseDuration(player) - ForgeweaveInnates.FRANCISCA_THROW.windUpTicks());
                    player.stopUsingItem();
                });
        helper.assertValueEqual(thrown.size(), 1, "axes thrown");
        return thrown.getFirst();
    }

    /** Lets the axe hit {@code target}, and the health that took. */
    private static float hit(FranciscaEntity thrown, LivingEntity target) {
        float before = target.getHealth();
        target.invulnerableTime = 0;
        thrown.onHitEntity(new EntityHitResult(target));
        return before - target.getHealth();
    }

    /** As if it had been stuck for a while, so that it can be picked up. */
    private static FranciscaEntity land(FranciscaEntity thrown) {
        CompoundTag tag = thrown.saveWithoutId(new CompoundTag());
        tag.putBoolean("inGround", true);
        tag.putByte("shake", (byte) 0);
        thrown.load(tag);
        return thrown;
    }

    private static void near(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < TOLERANCE, what + " should be " + expected + ", got " + actual);
    }


    private FranciscaGameTests() {}
}
