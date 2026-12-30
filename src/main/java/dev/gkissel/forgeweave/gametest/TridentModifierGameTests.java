package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import io.netty.channel.embedded.EmbeddedChannel;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.combat.Channeling;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.TridentItem;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.movement.TridentDash;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

import static dev.gkissel.forgeweave.gametest.TridentGameTests.forge;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.golem;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.hit;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.holder;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.id;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.lost;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.near;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.release;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.throwIt;
import static dev.gkissel.forgeweave.gametest.TridentGameTests.trident;

/**
 * Issue #1326's Impaling, Channeling and Riptide, and the prismarine repair.
 *
 * <p>Weather is the whole test world's, so what a thunderstorm changes is not tested here: every other test
 * would stand in the rain.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class TridentModifierGameTests {

    private static final BlockPos TARGET = new BlockPos(3, 2, 6);
    private static final double IRON_THROW = 8.0;

    // ------------------------------------------------------------------------------- Impaling

    /** At level 3: 4.5 more from 32 blocks, 9 from 64 and from anywhere farther. */
    @GameTest(template = "empty")
    public static void impalingGrowsWithTheDistance(GameTestHelper helper) {
        near(helper, IRON_THROW + 4.5, impaled(helper, 32.0, false), "a throw from 32 blocks");
        near(helper, 15.0 + 0.9 * 2.0, impaled(helper, 64.0, false), "a throw from 64 blocks, 17 past the damage cutoff");
        near(helper, 15.0 + 0.9 * 2.0, impaled(helper, 200.0, false), "a throw from 200 blocks");
        helper.succeed();
    }

    /** A target in water counts as 32 blocks away, and takes the 20% every wet target takes. */
    @GameTest(template = "empty")
    public static void impalingWorksUpCloseInWater(GameTestHelper helper) {
        near(helper, IRON_THROW * 1.2 + 4.5, impaled(helper, 4.0, true), "a throw from 4 blocks into water");
        helper.succeed();
    }

    private static float impaled(GameTestHelper helper, double distance, boolean water) {
        ServerPlayer player = holder(helper);
        modify(player.getMainHandItem(), "impaling", 3);
        ThrownToolEntity thrown = throwIt(helper, player);
        IronGolem golem = golem(helper);
        if (water) {
            helper.setBlock(TARGET, Blocks.WATER);
            golem.baseTick();
        }
        CompoundTag tag = thrown.saveWithoutId(new CompoundTag());
        ListTag origin = new ListTag();
        origin.add(DoubleTag.valueOf(golem.getX()));
        origin.add(DoubleTag.valueOf(golem.getY()));
        origin.add(DoubleTag.valueOf(golem.getZ() - distance));
        tag.put("forgeweave:origin", origin);
        thrown.load(tag);
        hit(thrown, golem);
        float lost = lost(golem);
        golem.discard();
        thrown.discard();
        return lost;
    }

    // ------------------------------------------------------------------------------- Channeling

    /** 5 damage to the target alone, no fire, and nothing for the oxidized copper it stands on. */
    @GameTest(template = "empty")
    public static void channelingStrikesOnlyItsTarget(GameTestHelper helper) {
        helper.setBlock(TARGET.below(), Blocks.OXIDIZED_COPPER);

        ServerPlayer player = holder(helper);
        IronGolem golem = golem(helper);
        IronGolem beside = golem(helper);
        List<LightningBolt> bolts = SpawnCapture.spawnedDuring(helper, LightningBolt.class,
                () -> new Channeling(2.0F).onHit(jabOf(helper, player, golem), 1.0F));
        helper.assertValueEqual(bolts.size(), 0, "bolts in the level, where they power rods and scrape copper");
        near(helper, Channeling.DAMAGE, lost(golem), "lightning damage");
        near(helper, 0.0, lost(beside), "damage to the one beside it");
        helper.assertTrue(golem.getRemainingFireTicks() <= 0, "nothing may burn");
        helper.runAfterDelay(10, () -> {
            helper.assertBlockPresent(Blocks.OXIDIZED_COPPER, TARGET.below());
            helper.succeed();
        });
    }

    /** A strike under the open sky in a storm charges a creeper, unless a mod says it was not struck. */
    @GameTest(template = "empty")
    public static void aProtectedCreeperIsNotStruck(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        Creeper creeper = helper.spawnWithNoFreeWill(EntityType.CREEPER, TARGET);
        Consumer<EntityStruckByLightningEvent> protect = event -> {
            if (event.getEntity() == creeper) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityStruckByLightningEvent.class, protect);
        try {
            Channeling.strike(helper.getLevel(), creeper, player, true);
        } finally {
            NeoForge.EVENT_BUS.unregister(protect);
        }
        helper.assertTrue(!creeper.isPowered() && lost(creeper) == 0.0F, "a cancelled strike must do nothing");
        creeper.hurt(creeper.damageSources().generic(), 1.0F); // The throw, which the lightning comes right after.
        Channeling.strike(helper.getLevel(), creeper, player, true);
        helper.assertTrue(creeper.isPowered(), "a strike in a storm must charge it");
        near(helper, 1.0 + Channeling.DAMAGE, lost(creeper), "damage to the creeper");
        helper.assertTrue(creeper.getRemainingFireTicks() <= 0, "it must not burn");
        creeper.discard();
        helper.succeed();
    }

    /** Only a client that has the chunk gets the bolt: another would keep it until the chunk arrives. */
    @GameTest(template = "empty")
    public static void theBoltGoesToWhoeverHasTheChunk(GameTestHelper helper) {
        IronGolem golem = golem(helper);
        ServerPlayer near = watcher(helper, golem.position());
        near.connection.chunkSender.sendNextChunks(near);
        ServerPlayer waiting = watcher(helper, golem.position());
        ServerPlayer far = watcher(helper, golem.position().add(0.0, 0.0, 200.0));
        far.connection.chunkSender.sendNextChunks(far);
        Channeling.strike(helper.getLevel(), golem, null, false);
        List<Long> bolts = Stream.of(near, waiting, far).map(TridentModifierGameTests::boltsSentTo).toList();
        List.of(near, waiting, far).forEach(helper.getLevel().getServer().getPlayerList()::remove);
        helper.assertValueEqual(bolts, List.of(1L, 0L, 0L),
                "bolts sent to one beside it, one still waiting for the chunk and one 200 blocks away");
        helper.succeed();
    }

    private static ServerPlayer watcher(GameTestHelper helper, Vec3 at) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.moveTo(at);
        helper.getLevel().getChunkSource().move(player);
        return player;
    }

    private static long boltsSentTo(ServerPlayer player) {
        return ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().stream()
                .filter(packet -> packet instanceof ClientboundAddEntityPacket add
                        && add.getType() == EntityType.LIGHTNING_BOLT)
                .count();
    }

    /** A kill by the lightning is the kill of the trident that called it, whatever its thrower holds by then. */
    @GameTest(template = "empty")
    public static void theLightningKillsForItsTrident(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack trident = player.getMainHandItem();
        trident.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("established")));
        modify(trident, "channeling", 10); // 10% a level, so this one always calls it.
        ThrownToolEntity thrown = throwIt(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, TARGET);
        pig.tickCount = 1;
        helper.assertTrue(pig.getHealth() > IRON_THROW, "the throw alone must not kill it");
        List<ItemStack> weapons = new ArrayList<>();
        Player[] killer = new Player[1];
        Consumer<LivingExperienceDropEvent> watch = event -> {
            if (event.getEntity() == pig) {
                killer[0] = event.getAttackingPlayer();
                weapons.addAll(CombatSeams.killWeapons(pig, player));
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingExperienceDropEvent.class, watch);
        try {
            hit(thrown, pig);
        } finally {
            NeoForge.EVENT_BUS.unregister(watch);
        }
        helper.assertTrue(pig.isDeadOrDying(), "the lightning must finish the pig");
        helper.assertTrue(killer[0] == player, "the pig's experience must be the thrower's, got " + killer[0]);
        helper.assertTrue(weapons.size() == 1 && ForgeweaveTraits.has(weapons.getFirst(), ForgeweaveTraits.ESTABLISHED),
                "the trident must count for it, got " + weapons);
        helper.succeed();
    }

    /** A second jab within 2 seconds calls nothing, however lucky. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void jabsCallLightningEveryTwoSecondsAtMost(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        IronGolem golem = golem(helper);
        Channeling certain = new Channeling(2.0F);
        certain.onHit(jabOf(helper, player, golem), 1.0F);
        certain.onHit(jabOf(helper, player, golem), 1.0F);
        near(helper, Channeling.DAMAGE, lost(golem), "damage of 2 jabs at once");
        helper.runAfterDelay(Channeling.JAB_TICKS, () -> {
            certain.onHit(jabOf(helper, player, golem), 1.0F);
            near(helper, 2 * Channeling.DAMAGE, lost(golem), "damage with one more jab 2 seconds later");
            helper.succeed();
        });
    }

    private static CombatHit jabOf(GameTestHelper helper, Player player, LivingEntity target) {
        return new CombatHit(helper.getLevel(), player.getMainHandItem(), player, target,
                player.damageSources().playerAttack(player));
    }

    // ------------------------------------------------------------------------------- Riptide

    /** In water at level 3 it leaves at vanilla's 3 blocks per tick, for 1 durability and nothing else. */
    @GameTest(template = "empty")
    public static void aDashInWaterIsVanillas(GameTestHelper helper) {
        ServerPlayer player = dasher(helper, 3);
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.WATER);
        player.baseTick();
        player.setOnGround(false);
        release(helper, player);
        near(helper, 3.0, player.getDeltaMovement().length(), "speed in water");
        helper.assertTrue(player.isAutoSpinAttack(), "it must spin");
        helper.assertTrue(player.getMainHandItem().getItem() instanceof TridentItem, "it must stay in the hand");
        helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "durability used");
        helper.assertValueEqual(player.getFoodData().getFoodLevel(), 20, "food left");
        helper.assertFalse(player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem()), "no rest after it");
        helper.succeed();
    }

    /** Dry: 53% of the speed, 1 hunger and a rest. In the air, in the rest or on an empty stomach, nothing. */
    @GameTest(template = "empty")
    public static void aDryDashIsWeakerAndCosts(GameTestHelper helper) {
        ServerPlayer player = dasher(helper, 1);
        player.setOnGround(false);
        release(helper, player);
        helper.assertFalse(player.isAutoSpinAttack(), "it must not dash from the air");
        helper.assertFalse(player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult()
                .consumesAction(), "nor wind up there");
        player.setOnGround(true);
        player.getFoodData().setFoodLevel(0);
        release(helper, player);
        helper.assertFalse(player.isAutoSpinAttack(), "it must not dash with no hunger left to pay");
        player.getFoodData().setFoodLevel(20);
        release(helper, player);
        near(helper, 1.5 * 0.53, player.getDeltaMovement().length(), "speed on dry ground");
        helper.assertValueEqual(player.getFoodData().getFoodLevel(), 19, "food left");
        helper.assertTrue(player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem()), "it must rest");
        helper.succeed();
    }

    /** Nobody dashes off a mount: the push would be the rider's alone. */
    @GameTest(template = "empty")
    public static void aRiderDoesNotDash(GameTestHelper helper) {
        ServerPlayer player = dasher(helper, 3);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(3, 2, 2));
        player.startRiding(pig, true);
        player.setOnGround(true);
        release(helper, player);
        helper.assertTrue(!player.isAutoSpinAttack() && player.getMainHandItem().getDamageValue() == 0,
                "a rider must stay in the saddle");
        player.stopRiding();
        pig.discard();
        helper.succeed();
    }

    /** Whoever the dash runs into takes a throw's damage: 8 with an all-iron trident. */
    @GameTest(template = "empty")
    public static void aDashHurtsLikeAThrow(GameTestHelper helper) {
        ServerPlayer player = dasher(helper, 1);
        player.setOnGround(true);
        release(helper, player);
        player.getAttribute(Attributes.ATTACK_SPEED).addOrUpdateTransientModifier(
                new AttributeModifier(id("trident_test"), 100.0, AttributeModifier.Operation.ADD_VALUE));
        player.fallDistance = 0.0F;
        IronGolem golem = golem(helper);
        golem.moveTo(player.position());
        player.aiStep();
        near(helper, IRON_THROW, lost(golem), "damage of a dash");
        helper.succeed();
    }

    /** The first 14 blocks after a dash are free, once. */
    @GameTest(template = "empty")
    public static void aDashSoftensOneFall(GameTestHelper helper) {
        ServerPlayer player = dasher(helper, 3);
        player.setOnGround(true);
        release(helper, player);
        near(helper, 0.0, CommonHooks.onLivingFall(player, TridentDash.SAFE_FALL, 1.0F)[0], "a fall of 14 blocks");
        near(helper, 6.0, CommonHooks.onLivingFall(player, 20.0F, 1.0F)[0], "what counts of 20 blocks");
        player.stopUsingItem();
        endSpin(player);
        player.setOnGround(true);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre(player));
        near(helper, 20.0, CommonHooks.onLivingFall(player, 20.0F, 1.0F)[0], "the next fall");
        helper.succeed();
    }

    /** Depth Strider waits for the end of the spin. */
    @GameTest(template = "empty")
    public static void depthStriderDoesNotSlowTheDash(GameTestHelper helper) {
        ServerPlayer player = dasher(helper, 3);
        AttributeInstance efficiency = player.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
        efficiency.setBaseValue(1.0);
        player.setOnGround(true);
        release(helper, player);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre(player));
        near(helper, 0.0, efficiency.getValue(), "Depth Strider III during the dash");
        endSpin(player);
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre(player));
        near(helper, 1.0, efficiency.getValue(), "Depth Strider III after it");
        helper.succeed();
    }

    private static ServerPlayer dasher(GameTestHelper helper, int level) {
        ServerPlayer player = holder(helper);
        modify(player.getMainHandItem(), "riptide", level);
        player.setDeltaMovement(Vec3.ZERO);
        return player;
    }

    /** What the last tick of a spin does. */
    private static void endSpin(ServerPlayer player) {
        player.startAutoSpinAttack(1, 0.0F, player.getMainHandItem());
        player.setDeltaMovement(Vec3.ZERO);
        player.aiStep();
    }

    // ------------------------------------------------------------------------------- the station

    /** One slot a level, and Riptide on the one hand or the three about throwing on the other. */
    @GameTest(template = "empty")
    public static void riptideRefusesTheOthers(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack trident = trident(helper, player);
        int slots = ForgeweaveModifiers.freeSlots(trident);
        ItemStack impaled = forge(helper, player, trident, new ItemStack(Items.POINTED_DRIPSTONE, 32));
        level(helper, impaled, "impaling", 2);
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(impaled), slots - 2, "slots left");
        ItemStack both = forge(helper, player, impaled, new ItemStack(Items.LIGHTNING_ROD, 4));
        level(helper, both, "channeling", 1);
        helper.assertTrue(forge(helper, player, impaled, new ItemStack(Items.BREEZE_ROD, 2)).isEmpty(),
                "Riptide must refuse a trident with Impaling");
        ItemStack dashing = forge(helper, player, trident, new ItemStack(Items.BREEZE_ROD, 2));
        level(helper, dashing, "riptide", 1);
        for (ItemStack[] reagents : List.of(new ItemStack[] {new ItemStack(Items.POINTED_DRIPSTONE, 16)},
                new ItemStack[] {new ItemStack(Items.LIGHTNING_ROD, 4)},
                new ItemStack[] {new ItemStack(Items.HEART_OF_THE_SEA), new ItemStack(Items.PRISMARINE_CRYSTALS, 8)})) {
            helper.assertTrue(forge(helper, player, dashing, reagents).isEmpty(),
                    "a trident with Riptide must refuse " + reagents[0]);
        }
        helper.succeed();
    }

    /** An iron trident mends 25 for a shard and 50 for a crystal, and takes no more than it needs. */
    @GameTest(template = "empty")
    public static void prismarineMendsAFixedAmount(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack trident = trident(helper, player);
        trident.setDamageValue(200);
        ItemStack mended = forge(helper, player, trident, new ItemStack(Items.PRISMARINE_SHARD, 2),
                new ItemStack(Items.PRISMARINE_CRYSTALS));
        helper.assertValueEqual(mended.getDamageValue(), 100, "damage left after 2 shards and 1 crystal");
        trident.setDamageValue(30);
        helper.assertValueEqual(forge(helper, player, trident, new ItemStack(Items.PRISMARINE_CRYSTALS, 5)).getDamageValue(), 0,
                "damage left after too many crystals");
        helper.succeed();
    }

    private static void level(GameTestHelper helper, ItemStack trident, String modifier, int level) {
        ModifierEntry entry = ForgeweaveModifiers.entry(trident, id(modifier));
        helper.assertTrue(entry != null && entry.level() == level, modifier + " should be at " + level + ", got " + entry);
    }

    private static void modify(ItemStack trident, String modifier, int level) {
        trident.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id(modifier), level)));
    }

    private TridentModifierGameTests() {}
}
