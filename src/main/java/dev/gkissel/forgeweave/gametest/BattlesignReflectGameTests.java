package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.entity.ArrowEntity;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.entity.KunaiEntity;
import dev.gkissel.forgeweave.entity.ShurikenEntity;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * Issue #1316: the battlesign's projectile reflect, with projectiles that really fly into the player.
 * {@code StationWeaponGameTests#battlesignReflectsAProjectileItIsFacing} calls {@code Player#hurt}
 * itself, so the arrow's own code never runs. That code is what used to undo the reflect, after
 * {@code hurt} had returned.
 *
 * <p>The blocker stands at the low-X end of the template looking along +X, and the shooter stands
 * {@value #RANGE} blocks in front of them.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class BattlesignReflectGameTests {

    private static final double RANGE = 9.0;
    private static final double SHOT_SPEED = 1.6;
    /** {@code ServerPlayer#spawnInvulnerableTime} is 60 ticks, and a blow inside it raises no damage event. */
    private static final int SPAWN_PROTECTION_TICKS = 65;
    private static final float FACING_SHOOTER = -90.0F;
    private static final float FACING_SIDEWAYS = 0.0F;
    /** How many running tests need players to be able to hurt each other. */
    private static int needPvp;

    private record Scene(ServerPlayer blocker, LivingEntity shooter) {}

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignSendsASkeletonArrowBack(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        AbstractArrow arrow = new Arrow(helper.getLevel(), scene.shooter(), new ItemStack(Items.ARROW), null);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        assertSentBack(helper, scene, arrow, () -> helper.assertTrue(
                arrow.pickup == AbstractArrow.Pickup.DISALLOWED,
                "a reflected mob arrow must not become collectable, got " + arrow.pickup));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignSendsAPlayersArrowBack(GameTestHelper helper) {
        ServerPlayer shooter = helper.makeMockServerPlayerInLevel();
        shooter.setGameMode(GameType.SURVIVAL);
        Scene scene = scene(helper, shooter);
        AbstractArrow arrow = new Arrow(helper.getLevel(), shooter, new ItemStack(Items.ARROW), null);
        arrow.setCritArrow(true);
        pvp(helper, 1);
        assertSentBack(helper, scene, arrow, () -> pvp(helper, -1));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignSendsATridentBack(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        assertSentBack(helper, scene,
                new ThrownTrident(helper.getLevel(), scene.shooter(), new ItemStack(Items.TRIDENT)), () -> {});
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignSendsAMaterialArrowBack(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        ItemStack ammo = CombatTraitGameTests.tool(ForgeweaveItems.TOOL_ARROW.get(), List.of(), 4.0F);
        ArrowEntity arrow = new ArrowEntity(ForgeweaveEntities.ARROW.get(), helper.getLevel(), scene.shooter(), ammo);
        arrow.setFlatDamage(4.0F);
        assertSentBack(helper, scene, arrow, () -> assertCost(helper, scene, 4));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignSendsAShurikenBack(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        ItemStack ammo = CombatTraitGameTests.tool(ForgeweaveItems.TOOL_SHURIKEN.get(), List.of(), 4.0F);
        int damage = (int) Math.ceil(ForgeweaveItems.TOOL_SHURIKEN.get().attackDamage(ammo));
        assertSentBack(helper, scene,
                new ShurikenEntity(helper.getLevel(), scene.shooter(), ammo),
                () -> assertCost(helper, scene, damage));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignSendsAKunaiBack(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        ItemStack ammo = CombatTraitGameTests.tool(ForgeweaveItems.TOOL_KUNAI.get(), List.of(), 4.0F);
        int damage = (int) Math.ceil(ForgeweaveItems.TOOL_KUNAI.get().attackDamage(ammo));
        assertSentBack(helper, scene, new KunaiEntity(helper.getLevel(), scene.shooter(), ammo),
                () -> assertCost(helper, scene, damage));
    }

    /** Loyalty brings a reflected trident home to whoever threw it, never to the blocker. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void battlesignSendsALoyaltyTridentHomeToItsThrower(GameTestHelper helper) {
        ServerPlayer thrower = tridentThrower(helper);
        Scene scene = scene(helper, thrower);
        ThrownTrident trident = new ThrownTrident(helper.getLevel(), thrower, loyaltyTrident(helper));
        assertReflectedHit(helper, scene, trident)
                .thenWaitUntil(() -> helper.assertTrue(trident.isNoPhysics(), "the trident must fly home"))
                .thenExecute(() -> {
                    helper.assertTrue(trident.getOwner() == thrower,
                            "a returning trident must be the thrower's again, got " + trident.getOwner());
                    trident.playerTouch(scene.blocker());
                    helper.assertTrue(!trident.isRemoved(), "the blocker must not catch a returning trident");
                    trident.playerTouch(thrower);
                    helper.assertTrue(trident.isRemoved(), "the thrower must catch their trident");
                    assertTridentEndsWithThrower(helper, scene, thrower);
                })
                .thenSucceed();
    }

    /** Without Loyalty the trident lands, and only the thrower can pick it up, as in vanilla. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void battlesignLeavesALandedTridentToItsThrower(GameTestHelper helper) {
        ServerPlayer thrower = tridentThrower(helper);
        Scene scene = scene(helper, thrower);
        ThrownTrident trident = new ThrownTrident(helper.getLevel(), thrower, new ItemStack(Items.TRIDENT));
        assertReflectedHit(helper, scene, trident)
                // A landed trident lets nobody take it for 7 ticks, so this waits for it to settle.
                .thenWaitUntil(() -> {
                    trident.playerTouch(scene.blocker());
                    trident.playerTouch(thrower);
                    helper.assertTrue(trident.isRemoved(), "the trident must land and be picked up");
                })
                .thenExecute(() -> assertTridentEndsWithThrower(helper, scene, thrower))
                .thenSucceed();
    }

    /** A drowned's trident is never collectable, Loyalty or not, and never comes home to the blocker. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void battlesignNeverHandsTheBlockerADrownedsTrident(GameTestHelper helper) {
        floor(helper);
        Mob drowned = helper.spawnWithNoFreeWill(EntityType.DROWNED, new Vec3(2.5 + RANGE, 2.0, 4.5));
        // A drowned burns in daylight without one.
        drowned.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        Scene scene = scene(helper, drowned);
        ThrownTrident trident = new ThrownTrident(helper.getLevel(), drowned, loyaltyTrident(helper));
        helper.assertTrue(trident.pickup == AbstractArrow.Pickup.DISALLOWED, "expected an uncollectable trident");
        assertReflectedHit(helper, scene, trident)
                .thenWaitUntil(() -> helper.assertTrue(trident.isNoPhysics(), "the trident must fly home"))
                .thenExecute(() -> {
                    helper.assertTrue(trident.getOwner() == drowned && trident.pickup == AbstractArrow.Pickup.DISALLOWED,
                            "the trident must go home to the drowned and stay uncollectable, got "
                                    + trident.getOwner() + " and " + trident.pickup);
                    trident.playerTouch(scene.blocker());
                    helper.assertTrue(!trident.isRemoved() && !holdsTrident(scene.blocker()),
                            "the blocker must not catch a drowned's trident");
                    helper.assertTrue(scene.blocker().getHealth() == scene.blocker().getMaxHealth(),
                            "the trident must not hurt the blocker again, blocker at " + scene.blocker().getHealth());
                    trident.discard();
                })
                .thenSucceed();
    }

    /** A piercing arrow looks for another target in the same tick, which must not be the mob behind the sign. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignStopsAPiercingArrowFromHittingWhoeverIsBehind(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        Mob behind = helper.spawnWithNoFreeWill(EntityType.PIG, new Vec3(0.7, 2.0, 4.5));
        behind.setNoGravity(true);
        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.enchant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.PIERCING), 4);
        AbstractArrow arrow = new Arrow(helper.getLevel(), scene.shooter(), new ItemStack(Items.ARROW), crossbow);
        helper.assertTrue(arrow.getPierceLevel() == 4, "expected a piercing arrow, got " + arrow.getPierceLevel());
        assertSentBack(helper, scene, arrow, () -> helper.assertTrue(behind.getHealth() == behind.getMaxHealth(),
                "a reflected piercing arrow must not go through the sign, pig at " + behind.getHealth()));
    }

    /** Creative players take no damage, so no damage event fires. 1.12 reflects for them anyway. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignSendsArrowsBackInCreative(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        scene.blocker().setGameMode(GameType.CREATIVE);
        scene.blocker().startUsingItem(InteractionHand.MAIN_HAND);
        assertSentBack(helper, scene,
                new Arrow(helper.getLevel(), scene.shooter(), new ItemStack(Items.ARROW), null), () -> {});
    }

    /** Looking away, the arrow lands like any other: nothing is reflected. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignDoesNotReflectWhileLookingAway(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        scene.blocker().setYRot(FACING_SIDEWAYS);
        AbstractArrow arrow = new Arrow(helper.getLevel(), scene.shooter(), new ItemStack(Items.ARROW), null);
        helper.startSequence().thenIdle(SPAWN_PROTECTION_TICKS)
                .thenExecute(() -> fire(helper, scene, arrow))
                .thenWaitUntil(() -> helper.assertTrue(scene.blocker().getHealth() < scene.blocker().getMaxHealth(),
                        "an arrow from the side must hurt the blocker"))
                .thenExecute(() -> helper.assertTrue(arrow.getOwner() == scene.shooter() && arrow.isRemoved(),
                        "an arrow from the side must land as usual, owner " + arrow.getOwner()))
                .thenSucceed();
    }

    /**
     * What a watching client is told on the tick of the reflect: the new speed and the new position, at
     * once. An arrow's tracker otherwise speaks up only every 20 ticks.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void battlesignReflectIsSentToClientsStraightAway(GameTestHelper helper) {
        Scene scene = scene(helper, skeleton(helper));
        AbstractArrow arrow = new Arrow(helper.getLevel(), scene.shooter(), new ItemStack(Items.ARROW), null);
        helper.startSequence().thenIdle(SPAWN_PROTECTION_TICKS).thenExecute(() -> {
            // Ticked by hand, never added to the level, so this tracker is the only one to read it.
            aim(scene, arrow);
            List<Packet<?>> sent = new ArrayList<>();
            ServerEntity tracker = new ServerEntity(helper.getLevel(), arrow, 20, true, sent::add);
            for (int tick = 0; tick < 20 && arrow.getOwner() != scene.blocker(); tick++) {
                sent.clear();
                arrow.tick();
                tracker.sendChanges();
            }
            helper.assertTrue(arrow.getOwner() == scene.blocker(), "the arrow must have been reflected");
            Vec3 motion = arrow.getDeltaMovement();
            helper.assertTrue(sent.stream().anyMatch(packet -> packet instanceof ClientboundSetEntityMotionPacket m
                            && new Vec3(m.getXa(), m.getYa(), m.getZa()).distanceTo(motion) < 0.01),
                    "clients must be sent the reflected speed " + motion + " on the same tick, got " + sent);
            helper.assertTrue(sent.stream().anyMatch(ClientboundMoveEntityPacket.PosRot.class::isInstance),
                    "clients must be sent the arrow's position on the same tick, got " + sent);
            arrow.discard();
        }).thenSucceed();
    }

    // ------------------------------------------------------------------------------- the scene

    private static Scene scene(GameTestHelper helper, LivingEntity shooter) {
        shooter.moveTo(helper.absoluteVec(new Vec3(2.5 + RANGE, 2.0, 4.5)));
        ServerPlayer blocker = helper.makeMockServerPlayerInLevel();
        blocker.setGameMode(GameType.SURVIVAL);
        blocker.moveTo(helper.absoluteVec(new Vec3(2.5, 2.0, 4.5)), FACING_SHOOTER, 0.0F);
        ItemStack sign = CombatTraitGameTests.tool(ForgeweaveItems.TOOL_BATTLESIGN.get(), List.of(), 3.0F);
        blocker.setItemInHand(InteractionHand.MAIN_HAND, sign);
        blocker.startUsingItem(InteractionHand.MAIN_HAND);
        return new Scene(blocker, shooter);
    }

    /** A wither skeleton, because a plain one burns in the test world's daylight. */
    private static Mob skeleton(GameTestHelper helper) {
        helper.setBlock(new BlockPos(11, 1, 4), Blocks.STONE);
        return helper.spawnWithNoFreeWill(EntityType.WITHER_SKELETON, new Vec3(2.5 + RANGE, 2.0, 4.5));
    }

    /** Level with the blocker's chest, one block short of the shooter, straight at the blocker. */
    private static void aim(Scene scene, AbstractArrow arrow) {
        Vec3 from = scene.shooter().position().add(-1.0, 1.3, 0.0);
        arrow.moveTo(from);
        arrow.shoot(-1.0, 0.0, 0.0, (float) SHOT_SPEED, 0.0F);
    }

    private static void fire(GameTestHelper helper, Scene scene, AbstractArrow arrow) {
        aim(scene, arrow);
        helper.getLevel().addFreshEntity(arrow);
    }

    /**
     * Fires {@code arrow} and checks the whole trip: two ticks after the sign catches it, it is flying
     * where the blocker looks, faster than it came and owned by them; then it hurts whoever shot it, and
     * the blocker has lost nothing.
     */
    private static void assertSentBack(GameTestHelper helper, Scene scene, AbstractArrow arrow, Runnable afterwards) {
        ServerPlayer blocker = scene.blocker();
        LivingEntity shooter = scene.shooter();
        float[] shooterHealth = new float[1];
        helper.startSequence().thenIdle(SPAWN_PROTECTION_TICKS)
                .thenExecute(() -> {
                    shooterHealth[0] = shooter.getHealth();
                    fire(helper, scene, arrow);
                })
                .thenWaitUntil(() -> helper.assertTrue(arrow.getOwner() == blocker,
                        "the blocker must become the projectile's owner, got " + arrow.getOwner()))
                .thenIdle(2)
                .thenExecute(() -> {
                    Vec3 motion = arrow.getDeltaMovement();
                    helper.assertTrue(motion.normalize().dot(blocker.getLookAngle()) > 0.98,
                            "the projectile must fly where the blocker looks, got " + motion);
                    helper.assertTrue(motion.length() > SHOT_SPEED && motion.length() < SHOT_SPEED + 0.25,
                            "it must leave a little faster than it came, got " + motion.length());
                })
                .thenWaitUntil(() -> helper.assertTrue(shooter.getHealth() < shooterHealth[0],
                        "the projectile must hurt whoever shot it, projectile at " + arrow.position()))
                .thenExecute(() -> {
                    helper.assertTrue(shooter.getLastDamageSource() != null
                                    && shooter.getLastDamageSource().getDirectEntity() == arrow
                                    && shooter.getLastDamageSource().getEntity() == blocker,
                            "the hit must be credited to the blocker, got " + shooter.getLastDamageSource());
                    helper.assertTrue(blocker.getHealth() == blocker.getMaxHealth(),
                            "a reflected projectile must cost no health, blocker at " + blocker.getHealth());
                    if (!blocker.getAbilities().invulnerable) {
                        helper.assertTrue(ToolLevel.of(blocker.getMainHandItem()).xp() > 0
                                        && blocker.getMainHandItem().getDamageValue() > 0,
                                "a reflect must pay blocking XP and cost durability");
                    }
                    afterwards.run();
                    arrow.discard();
                })
                .thenSucceed();
    }

    /**
     * PvP is off by default on a GameTest server, where players' arrows pass through each other. These tests run at
     * the same time and share the server, so it goes off again only when the last one that needs it is done.
     */
    private static void pvp(GameTestHelper helper, int more) {
        needPvp += more;
        helper.getLevel().getServer().setPvpAllowed(needPvp > 0);
    }

    /** A survival player who can be hit by another player's trident, standing on solid ground. */
    private static ServerPlayer tridentThrower(GameTestHelper helper) {
        floor(helper);
        ServerPlayer thrower = helper.makeMockServerPlayerInLevel();
        thrower.setGameMode(GameType.SURVIVAL);
        pvp(helper, 1);
        return thrower;
    }

    /** Stone under the shooter, so a trident that drops off them lands instead of falling away. */
    private static void floor(GameTestHelper helper) {
        for (int x = 8; x <= 13; x++) {
            for (int z = 3; z <= 5; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    private static ItemStack loyaltyTrident(GameTestHelper helper) {
        ItemStack stack = new ItemStack(Items.TRIDENT);
        stack.enchant(helper.getLevel().registryAccess()
                .registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.LOYALTY), 3);
        return stack;
    }

    /** Fires {@code trident} at the sign and waits until it has been sent back into whoever threw it. */
    private static GameTestSequence assertReflectedHit(
            GameTestHelper helper, Scene scene, ThrownTrident trident) {
        LivingEntity thrower = scene.shooter();
        float[] health = new float[1];
        return helper.startSequence().thenIdle(SPAWN_PROTECTION_TICKS)
                .thenExecute(() -> {
                    health[0] = thrower.getHealth();
                    fire(helper, scene, trident);
                })
                .thenWaitUntil(() -> helper.assertTrue(trident.getOwner() == scene.blocker(),
                        "the sign must send the trident back, owner " + trident.getOwner()))
                .thenWaitUntil(() -> helper.assertTrue(thrower.getHealth() < health[0],
                        "the trident must hit its thrower, trident at " + trident.position()))
                .thenExecute(() -> helper.assertTrue(thrower.getLastDamageSource() != null
                                && thrower.getLastDamageSource().getEntity() == scene.blocker(),
                        "the hit must be credited to the blocker, got " + thrower.getLastDamageSource()));
    }

    private static void assertTridentEndsWithThrower(GameTestHelper helper, Scene scene, ServerPlayer thrower) {
        helper.assertTrue(holdsTrident(thrower) && !holdsTrident(scene.blocker()),
                "the trident must end up with its thrower, not the blocker");
        helper.assertTrue(scene.blocker().getHealth() == scene.blocker().getMaxHealth(),
                "the trident must not hurt the blocker again, blocker at " + scene.blocker().getHealth());
        pvp(helper, -1);
    }

    private static boolean holdsTrident(ServerPlayer player) {
        return player.getInventory().hasAnyMatching(stack -> stack.is(Items.TRIDENT));
    }

    /** Durability and blocking XP both follow the damage stopped. */
    private static void assertCost(GameTestHelper helper, Scene scene, int damage) {
        ItemStack sign = scene.blocker().getMainHandItem();
        helper.assertTrue(sign.getDamageValue() == damage && ToolLevel.of(sign).xp() == damage,
                "stopping " + damage + " damage must cost as much durability and grant as much XP, got "
                        + sign.getDamageValue() + " and " + ToolLevel.of(sign).xp());
    }

    private BattlesignReflectGameTests() {}
}
