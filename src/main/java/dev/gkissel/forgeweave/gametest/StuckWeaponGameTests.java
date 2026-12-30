package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.stream.IntStream;

import org.joml.Vector3f;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.entity.FranciscaEntity;
import dev.gkissel.forgeweave.entity.HitPlace;
import dev.gkissel.forgeweave.entity.KunaiEntity;
import dev.gkissel.forgeweave.entity.ShurikenEntity;
import dev.gkissel.forgeweave.entity.StuckWeaponPayload;
import dev.gkissel.forgeweave.entity.StuckWeapons;
import dev.gkissel.forgeweave.entity.ThrownAmmoEntity;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Issue #1499's thrown weapons in what they hit. A shuriken and a kunai are used up and only drawn there. A
 * throwing axe is still in the world: it goes along with its target, drops, and goes back into its tool once,
 * whatever becomes of the target.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class StuckWeaponGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final Vec3 TARGET = new Vec3(3.5, 2.0, 6.5);
    private static final double TOLERANCE = 0.01;
    private static final int IRON_THROW = 77;
    /** {@code ServerPlayer#spawnInvulnerableTime}'s initial value, private there. Only its own tick() counts it down. */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;

    // ------------------------------------------------------------------------------- shuriken and kunai

    /** The client gets the weapon and the place, the target no arrow, and the world nothing. */
    @GameTest(template = "empty")
    public static void aUsedUpWeaponIsOnlyDrawn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = thrower(helper);
        ItemStack kunai = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_KUNAI.get()), List.of("iron", "wood"));
        ItemStack shuriken = ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHURIKEN.get()), List.of("iron", "iron", "iron", "iron"));
        IronGolem golem = golem(helper);
        for (ThrownAmmoEntity thrown : List.of(new KunaiEntity(level, player, AmmoToolItem.projectileStack(kunai)),
                new ShurikenEntity(level, player, AmmoToolItem.projectileStack(shuriken)))) {
            aim(thrown, golem);
            level.addFreshEntity(thrown);
            HitPlace place = HitPlace.of(thrown, golem);
            new StuckWeaponPayload(golem.getId(), thrown.getId(), place.at(), place.along()).show(level);
            golem.invulnerableTime = 0;
            thrown.onHitEntity(new EntityHitResult(golem));
            helper.assertTrue(thrown.isRemoved(), "a hit must use up " + thrown);
            helper.assertValueEqual(golem.getArrowCount(), 0, "vanilla arrows in the target after " + thrown);
        }
        List<StuckWeapons.Stuck> drawn = StuckWeapons.in(golem);
        helper.assertTrue(drawn.size() == 2 && drawn.get(0).stack().is(ForgeweaveItems.TOOL_KUNAI.get())
                && drawn.get(1).stack().is(ForgeweaveItems.TOOL_SHURIKEN.get()), "both must be drawn, got " + drawn.size());
        golem.kill();
        helper.assertTrue(StuckWeapons.in(golem).isEmpty(), "nothing is drawn in a dead target");
        helper.succeed();
    }

    /** Six at most, and each for half a minute. */
    @GameTest(template = "empty")
    public static void usedUpWeaponsGoAfterAWhile(GameTestHelper helper) {
        IronGolem golem = golem(helper);
        HitPlace place = new HitPlace(new Vector3f(), new Vector3f(1.0F, 0.0F, 0.0F));
        List<ItemStack> all = IntStream.range(0, 8)
                .mapToObj(i -> new ItemStack(ForgeweaveItems.TOOL_KUNAI.get())).toList();
        all.forEach(stack -> StuckWeapons.add(golem, stack, place));
        List<StuckWeapons.Stuck> drawn = StuckWeapons.in(golem);
        helper.assertValueEqual(drawn.size(), StuckWeapons.LIMIT, "weapons in one body");
        helper.assertTrue(drawn.getFirst().stack() == all.get(2) && drawn.getLast().stack() == all.get(7), "the oldest must make room");
        golem.tickCount += StuckWeapons.LIFETIME - 1;
        helper.assertValueEqual(StuckWeapons.in(golem).size(), StuckWeapons.LIMIT, "weapons just before the time is up");
        golem.tickCount++;
        helper.assertTrue(StuckWeapons.in(golem).isEmpty(), "and then they are gone");
        helper.succeed();
    }

    /** The place is on the side that was hit, and turns with the body. */
    @GameTest(template = "empty")
    public static void thePlaceTurnsWithTheBody(GameTestHelper helper) {
        IronGolem golem = golem(helper);
        KunaiEntity kunai = new KunaiEntity(ForgeweaveEntities.KUNAI.get(), helper.getLevel());
        kunai.setPos(golem.position().add(0.0, 1.0, 1.5));
        kunai.setDeltaMovement(0.0, 0.0, -2.0);
        HitPlace place = HitPlace.of(kunai, golem);
        near(helper, golem.position().add(0.0, 1.0, golem.getBbWidth() / 2.0), place.on(golem), "place on the front");
        golem.yBodyRot = 90.0F; // Its front looks to -x now.
        near(helper, golem.position().add(-golem.getBbWidth() / 2.0, 1.0, 0.0), place.on(golem), "place after a turn");
        near(helper, new Vec3(1.0, 0.0, 0.0), place.facing(golem), "way it flew, after a turn");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- throwing axe

    /** It goes where its target goes, nobody can take it out, and after five seconds it drops. */
    @GameTest(template = "empty")
    public static void anAxeStaysForFiveSeconds(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        IronGolem golem = golem(helper);
        FranciscaEntity axe = stick(helper, player, golem);
        Vec3 offset = axe.position().subtract(golem.position());
        golem.setPos(golem.position().add(2.0, 1.0, 0.0));
        ticks(axe, 1);
        near(helper, golem.position().add(offset), axe.position(), "axe after its target moved");
        axe.playerTouch(player);
        ticks(axe, FranciscaEntity.STUCK_TICKS - 2);
        helper.assertTrue(axe.isStuck() && !axe.isRemoved(), "it must still be in the target after "
                + FranciscaEntity.STUCK_TICKS + " ticks");
        ticks(axe, 1);
        dropped(helper, player, axe);
        helper.succeed();
    }

    /** A blow that kills has nothing to stick in. A target that dies later lets the axe go. */
    @GameTest(template = "empty")
    public static void anAxeDropsWhenItsTargetDies(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, TARGET);
        FranciscaEntity killer = thrown(helper, player);
        hit(killer, pig);
        helper.assertTrue(pig.isDeadOrDying() && !killer.isStuck(), "it must drop from a target it killed");
        killer.discard();
        player.getMainHandItem().setDamageValue(0);
        IronGolem golem = golem(helper);
        FranciscaEntity axe = stick(helper, player, golem);
        golem.kill();
        ticks(axe, 1);
        dropped(helper, player, axe);
        helper.succeed();
    }

    /** A target that despawns, or whose chunk is unloaded, leaves the axe where it was. */
    @GameTest(template = "empty")
    public static void anAxeDropsWhenItsTargetIsGone(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        for (Entity.RemovalReason reason : List.of(Entity.RemovalReason.DISCARDED, Entity.RemovalReason.UNLOADED_TO_CHUNK)) {
            IronGolem golem = golem(helper);
            FranciscaEntity axe = stick(helper, player, golem);
            Vec3 last = axe.position();
            golem.remove(reason);
            ticks(axe, 1);
            helper.assertTrue(axe.position().distanceTo(last) < 0.5, "it must drop where it was last, after " + reason);
            dropped(helper, player, axe);
        }
        helper.succeed();
    }

    /** A target that goes to another dimension does not take the axe along. */
    @GameTest(template = "empty")
    public static void anAxeStaysInItsDimension(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        IronGolem golem = golem(helper);
        FranciscaEntity axe = stick(helper, player, golem);
        helper.assertFalse(axe.canUsePortal(true), "a portal is the target's to go through");
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        Entity there = golem.changeDimension(new DimensionTransition(nether, new Vec3(0.5, 100.0, 0.5), Vec3.ZERO,
                0.0F, 0.0F, DimensionTransition.DO_NOTHING));
        ticks(axe, 1);
        dropped(helper, player, axe);
        if (there != null) {
            there.discard();
        }
        helper.succeed();
    }

    /** A player who dies or logs out leaves it behind. */
    @GameTest(template = "empty")
    public static void anAxeDropsWhenAPlayerLeaves(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        ServerPlayer victim = target(helper);
        FranciscaEntity axe = stick(helper, player, victim);
        axe.playerTouch(victim);
        helper.assertFalse(axe.isRemoved(), "the player it is in cannot take it out");
        victim.setHealth(0.0F);
        ticks(axe, 1);
        dropped(helper, player, axe);
        ServerPlayer leaver = target(helper);
        axe = stick(helper, player, leaver);
        leaver.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        ticks(axe, 1);
        dropped(helper, player, axe);
        helper.succeed();
    }

    /** A server that closes saves an axe that lies there, and nothing with the target. */
    @GameTest(template = "empty")
    public static void anAxeThatWasSavedDrops(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        IronGolem golem = golem(helper);
        FranciscaEntity axe = stick(helper, player, golem);
        CompoundTag tag = axe.saveWithoutId(new CompoundTag());
        Vec3 last = axe.position();
        axe.discard();
        FranciscaEntity loaded = ForgeweaveEntities.FRANCISCA.get().create(helper.getLevel());
        loaded.load(tag);
        helper.assertTrue(helper.getLevel().addFreshEntity(loaded), "the level must take it");
        near(helper, last, loaded.position(), "loaded axe");
        dropped(helper, player, loaded);
        helper.succeed();
    }

    /** One that its target took below the world goes straight back into the tool. */
    @GameTest(template = "empty")
    public static void anAxeComesBackFromBelowTheWorld(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        ItemStack held = player.getMainHandItem();
        IronGolem golem = golem(helper);
        FranciscaEntity axe = stick(helper, player, golem);
        intoTheVoid(helper, golem);
        ticks(axe, 1);
        helper.assertTrue(axe.isRemoved(), "it must not go on falling");
        helper.assertValueEqual(held.getDamageValue(), 0, "damage on the tool");
        ticks(axe, 1);
        helper.assertValueEqual(held.getDamageValue(), 0, "damage on the tool a tick later");
        golem.discard();
        helper.succeed();
    }

    /** With its thrower away or their tool put away, it lies where its target last stood. */
    @GameTest(template = "empty")
    public static void anAxeNobodyCanTakeWaitsAtASafePlace(GameTestHelper helper) {
        helper.setBlock(BlockPos.containing(TARGET).below(), Blocks.STONE);
        for (boolean online : new boolean[] {true, false}) {
            ServerPlayer player = thrower(helper);
            ItemStack held = player.getMainHandItem();
            IronGolem golem = golem(helper);
            FranciscaEntity axe = stick(helper, player, golem);
            golem.setOnGround(true);
            ticks(axe, 1);
            Vec3 last = golem.position();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            if (!online) {
                helper.getLevel().getServer().getPlayerList().remove(player);
            }
            golem.setOnGround(false);
            intoTheVoid(helper, golem);
            axe.hasImpulse = false;
            axe.tick();
            helper.assertTrue(axe.hasImpulse, "clients must hear of the new place at once");
            near(helper, last, axe.position(), "the axe, with its thrower " + (online ? "there" : "away"));
            golem.discard();
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            dropped(helper, player, axe);
        }
        helper.succeed();
    }

    /** In another dimension the safe place is where it came out, not the old coordinates. */
    @GameTest(template = "empty")
    public static void aSafePlaceIsOfItsDimension(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        IronGolem golem = golem(helper);
        FranciscaEntity axe = stick(helper, player, golem);
        golem.discard();
        ticks(axe, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        Vec3 exit = new Vec3(0.5, 100.0, 0.5);
        FranciscaEntity there = (FranciscaEntity) axe.changeDimension(new DimensionTransition(nether, exit, Vec3.ZERO,
                0.0F, 0.0F, DimensionTransition.DO_NOTHING));
        helper.assertTrue(there != null, "it must go through");
        ticks(there, 1);
        there.setPos(0.5, nether.getMinBuildHeight() - 100.0, 0.5);
        ticks(there, 1);
        helper.assertTrue(!there.isRemoved() && there.position().distanceTo(exit) < 1.0, "it must lie at " + exit + ", got " + there.position());
        there.discard();
        helper.succeed();
    }

    /** What does not fit in the tool stays in the axe. */
    @GameTest(template = "empty")
    public static void anAxeKeepsWhatTheToolHasNoRoomFor(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        ItemStack held = player.getMainHandItem();
        IronGolem golem = golem(helper);
        FranciscaEntity axe = stick(helper, player, golem);
        held.setDamageValue(30); // repaired in the meantime
        intoTheVoid(helper, golem);
        ticks(axe, 1);
        helper.assertValueEqual(held.getDamageValue(), 0, "damage on the tool");
        helper.assertTrue(!axe.isRemoved() && AmmoToolItem.points(axe.ammo()) == IRON_THROW - 30, "the rest must stay in the axe");
        helper.assertTrue(axe.getY() > helper.getLevel().getMinBuildHeight(), "and the axe in the world");
        axe.discard();
        golem.discard();
        helper.succeed();
    }

    /** One that a battlesign sent below the world is its thrower's. A plain miss is gone. */
    @GameTest(template = "empty")
    public static void anAxeThatWasSentBackIsItsThrowers(GameTestHelper helper) {
        ServerPlayer player = thrower(helper);
        ItemStack held = player.getMainHandItem();
        FranciscaEntity axe = thrown(helper, player);
        axe.setOwner(golem(helper));
        axe.setPos(axe.getX(), helper.getLevel().getMinBuildHeight() - 100.0, axe.getZ());
        ticks(axe, 1);
        helper.assertTrue(axe.isRemoved() && held.getDamageValue() == 0, "it must go back to the player who threw it");
        axe = thrown(helper, player);
        axe.setPos(axe.getX(), helper.getLevel().getMinBuildHeight() - 100.0, axe.getZ());
        ticks(axe, 1);
        helper.assertTrue(axe.isRemoved() && held.getDamageValue() == IRON_THROW, "one that hit nothing must be gone");
        helper.succeed();
    }

    private static void intoTheVoid(GameTestHelper helper, LivingEntity target) {
        target.setPos(target.getX(), helper.getLevel().getMinBuildHeight() - 100.0, target.getZ());
    }

    /** A client that leaves a level remembers none of its bodies. */
    @GameTest(template = "empty")
    public static void aLevelThatIsLeftIsForgotten(GameTestHelper helper) {
        IronGolem golem = golem(helper);
        StuckWeapons.add(golem, new ItemStack(ForgeweaveItems.TOOL_KUNAI.get()), new HitPlace(new Vector3f(), new Vector3f(1.0F, 0.0F, 0.0F)));
        StuckWeapons.forget(helper.getLevel().getServer().getLevel(Level.NETHER));
        helper.assertValueEqual(StuckWeapons.in(golem).size(), 1, "weapons after leaving another level");
        StuckWeapons.forget(helper.getLevel());
        helper.assertTrue(StuckWeapons.in(golem).isEmpty(), "and none after leaving this one");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- helpers

    private static IronGolem golem(GameTestHelper helper) {
        return helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET);
    }

    private static ServerPlayer target(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
        player.setHealth(200.0F);
        for (int tick = 0; tick < SPAWN_INVULNERABLE_TICKS; tick++) {
            player.tick();
        }
        player.moveTo(helper.absoluteVec(TARGET), 0.0F, 0.0F);
        return player;
    }

    private static ServerPlayer thrower(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.moveTo(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)), 0.0F, 0.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_FRANCISCA.get()), List.of("iron", "iron")));
        return player;
    }

    private static FranciscaEntity thrown(GameTestHelper helper, ServerPlayer player) {
        ThrownAmmoEntity axe = ThrownAmmoEntity.launch(FranciscaEntity::new, helper.getLevel(), player,
                InteractionHand.MAIN_HAND, 1.6F);
        helper.assertValueEqual(player.getMainHandItem().getDamageValue(), IRON_THROW, "damage a throw costs");
        return (FranciscaEntity) axe;
    }

    private static void aim(ThrownAmmoEntity thrown, LivingEntity target) {
        thrown.setPos(target.position().add(0.0, target.getBbHeight() / 2.0, -1.0));
        thrown.setDeltaMovement(0.0, 0.0, 1.6);
    }

    private static void hit(FranciscaEntity axe, LivingEntity target) {
        aim(axe, target);
        target.invulnerableTime = 0;
        boolean pvp = target.getServer().isPvpAllowed();
        target.getServer().setPvpAllowed(true); // The test server starts with it off.
        axe.onHitEntity(new EntityHitResult(target));
        target.getServer().setPvpAllowed(pvp);
    }

    private static FranciscaEntity stick(GameTestHelper helper, ServerPlayer player, LivingEntity target) {
        FranciscaEntity axe = thrown(helper, player);
        hit(axe, target);
        helper.assertTrue(axe.isStuck() && axe.stuckIn() == target, "it must be in " + target);
        ticks(axe, 1);
        return axe;
    }

    private static void ticks(FranciscaEntity axe, int count) {
        for (int i = 0; i < count; i++) {
            axe.tick();
        }
    }

    /** It is loose, hurts nobody, and its thrower picks it up once. */
    private static void dropped(GameTestHelper helper, ServerPlayer player, FranciscaEntity axe) {
        ItemStack held = player.getMainHandItem();
        helper.assertTrue(!axe.isStuck() && axe.stuckIn() == null && !axe.isRemoved(), "it must be loose and still there");
        helper.assertFalse(axe.canHitEntity(player), "it must hurt nobody any more");
        CompoundTag tag = axe.saveWithoutId(new CompoundTag());
        tag.putBoolean("inGround", true);
        tag.putByte("shake", (byte) 0);
        axe.load(tag);
        axe.playerTouch(player);
        helper.assertTrue(axe.isRemoved(), "its thrower must be able to pick it up");
        helper.assertValueEqual(held.getDamageValue(), 0, "damage on the tool after picking it up");
        held.setDamageValue(IRON_THROW);
        axe.playerTouch(player);
        helper.assertValueEqual(held.getDamageValue(), IRON_THROW, "damage on the tool after touching it again");
        held.setDamageValue(0);
    }

    private static void near(GameTestHelper helper, Vec3 expected, Vec3 actual, String what) {
        helper.assertTrue(expected.distanceTo(actual) < TOLERANCE, what + " should be " + expected + ", got " + actual);
    }

    private StuckWeaponGameTests() {}
}
