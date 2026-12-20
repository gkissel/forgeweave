package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Objects;

import net.minecraft.core.BlockPos;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.level.gamerules.GameRules;

import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.EventHooks;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.SpearItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolStats;

/**
 * Issue #1261's verification for the spear: what it assembles into and its pace per tier, its reach, the
 * stab that goes through everybody in line, the held charge and its stages, who both leave alone, the
 * close-range penalty, and the station work every tool goes through (modifiers, part swap, repair)
 * ending with the XP it earns.
 *
 * <p>Damage is read off an iron golem, {@link KatanaGameTests}'s staging: 100 health and no armor, so the
 * health lost is the damage dealt. A mock player is never ticked as a client would tick it, so a test says
 * itself how fast the holder moves ({@link #move}) and that the stab is charged up ({@link #chargedUp}).
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SpearGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    /**
     * Where targets stand. The plot is walled with barriers, and a spear does not go through walls, so its
     * holder needs 5 blocks of room inside.
     */
    private static final BlockPos FAR_END = new BlockPos(3, 2, 6);
    private static final List<String> IRON = List.of("iron", "iron", "iron");
    private static final float BLOW = 10.0F;
    /** Blocks per second: a walk, a sprint, and a horse past iron's 11 for unseating a rider. */
    private static final double WALK = 4.3;
    private static final double SPRINT = 5.6;
    private static final double GALLOP = 12.0;
    /** Held ticks at which an iron spear has been ready for a moment, and past each of its stages. */
    private static final int READY = 13;
    private static final int PAST_DISMOUNT = 12 + 51;
    private static final int PAST_KNOCKBACK = 12 + 136;
    private static final int PAST_DAMAGE = 12 + 226;
    /** Vanilla's, the same for all of its spears. */
    private static final int CONTACT_TICKS = 10;
    private static final float TOLERANCE = 0.01F;

    /**
     * An iron spear is vanilla's iron spear: 2 attack on the player's own 1, a stab every 0.95 seconds.
     * The durability is Forgeweave's, (204 + 50) x 0.85 + 60 against vanilla's 250.
     */
    @GameTest(template = "empty")
    public static void anIronSpearMatchesVanillasIronSpear(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);

        ToolStats.Stats stats = spear.get(ForgeweaveDataComponents.TOOL_STATS.get());
        helper.assertTrue(stats != null && stats.durability() == 276,
                "an iron spear should have 276 durability, got " + stats);
        equip(player, spear);
        near(helper, 3.0, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage with the player's own 1");
        near(helper, 1.0 / 0.95, player.getAttributeValue(Attributes.ATTACK_SPEED), "attack speed");

        // The rest is vanilla's own component for component. Only the reach differs, by having no near end.
        ItemStack vanilla = new ItemStack(Items.IRON_SPEAR);
        for (DataComponentType<?> type : List.of(DataComponents.KINETIC_WEAPON, DataComponents.PIERCING_WEAPON,
                DataComponents.MINIMUM_ATTACK_CHARGE, DataComponents.ATTACK_ANIMATION, DataComponents.USE_EFFECTS)) {
            helper.assertTrue(Objects.equals(vanilla.get(type), spear.get(type)),
                    type + " should be vanilla's " + vanilla.get(type) + ", got " + spear.get(type));
        }
        AttackRange range = vanilla.get(DataComponents.ATTACK_RANGE);
        helper.assertTrue(new AttackRange(0.0F, range.maxReach(), 0.0F, range.maxCreativeReach(), range.hitboxMargin(),
                range.mobFactor()).equals(spear.get(DataComponents.ATTACK_RANGE)),
                "the reach should end where vanilla's does, got " + spear.get(DataComponents.ATTACK_RANGE));
        helper.succeed();
    }

    /** Wood is quick and weak, manyullyn slow and strong, and paper never goes below a bare hand. */
    @GameTest(template = "empty")
    public static void theHeadSetsThePace(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        double[] wood = pace(helper, player, "wood");
        double[] iron = pace(helper, player, "iron");
        double[] manyullyn = pace(helper, player, "manyullyn");
        near(helper, 1.0, wood[0], "a wooden spear's stab");
        near(helper, 1.0 / 0.65, wood[1], "a wooden spear's attack speed");
        helper.assertTrue(manyullyn[0] > iron[0] && manyullyn[1] < iron[1],
                "a manyullyn spear must hit harder and slower than an iron one");
        near(helper, 1.0, pace(helper, player, "paper")[0], "a paper spear's stab");
        helper.succeed();
    }

    private static double[] pace(GameTestHelper helper, Player player, String head) {
        equip(player, ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SPEAR.get()), List.of("iron", head, "iron")));
        return new double[] {player.getAttributeValue(Attributes.ATTACK_DAMAGE),
                player.getAttributeValue(Attributes.ATTACK_SPEED)};
    }

    /**
     * The reach is the vanilla attribute, read here the way the server checks an attack packet
     * ({@code Player#isWithinEntityInteractionRange}). A golem 4 blocks out is hittable with a spear and not
     * with a broadsword, nor with a Broken spear, nor with a spear in the off hand.
     */
    @GameTest(template = "empty")
    public static void theSpearReachesFourAndAHalfBlocks(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        ItemStack broadsword = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_BROADSWORD.get()), IRON);
        IronGolem golem = golemAt(helper, player, 4.0);

        equip(player, broadsword);
        near(helper, 3.0, player.entityInteractionRange(), "a broadsword's reach");
        helper.assertFalse(player.isWithinEntityInteractionRange(golem.getBoundingBox(), 0.0), "a broadsword must not reach 4 blocks");

        equip(player, spear);
        near(helper, 3.0 + SpearItem.REACH_BONUS, player.entityInteractionRange(), "a spear's reach");
        helper.assertTrue(player.isWithinEntityInteractionRange(golem.getBoundingBox(), 0.0), "a spear must reach 4 blocks");
        helper.assertTrue(player.blockInteractionRange() == 4.5, "mining reach is not the spear's business");

        ItemStack farReach = spear.copy();
        farReach.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("far_reach"), 1)));
        equip(player, farReach);
        helper.assertTrue(player.entityInteractionRange() > 3.0 + SpearItem.REACH_BONUS,
                "Far Reach must add to the spear's reach, not replace it");
        near(helper, player.entityInteractionRange(), farReach.get(DataComponents.ATTACK_RANGE).maxReach(),
                "how far a Far Reach spear stabs");

        ItemStack broken = spear.copy();
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        equip(player, broken);
        near(helper, 3.0, player.entityInteractionRange(), "a Broken spear's reach");
        near(helper, 1.0, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "a Broken spear's attack");

        boolean[] offhandModifier = {false};
        spear.forEachModifier(EquipmentSlot.OFFHAND, (attribute, modifier) -> offhandModifier[0] = true);
        helper.assertFalse(offhandModifier[0], "a spear in the off hand must grant nothing");
        golem.discard();
        helper.succeed();
    }

    /** One stab hurts everybody in line once, nobody beside it, and nobody past a block. */
    @GameTest(template = "empty")
    public static void aStabGoesThroughTheWholeLine(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        Zombie first = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, FAR_END);
        standAway(player, first, 2.5);
        Zombie second = zombieBehind(helper, first, 1.0);
        Zombie beside = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, FAR_END);
        beside.snapTo(first.position().add(1.2, 0.0, 0.0));

        helper.assertFalse(stab(player), "a stab must wait for the full cooldown");
        chargedUp(player);
        helper.assertTrue(stab(player), "a charged stab must go off");
        helper.assertTrue(hurt(first) && hurt(second), "both zombies in line must be hurt");
        helper.assertFalse(hurt(beside), "a zombie beside the line must not be hurt");
        near(helper, lost(first), lost(second), "the second zombie's wound");
        helper.assertTrue(player.getMainHandItem().getDamageValue() == 2,
                "two hits must cost 2 durability, got " + player.getMainHandItem().getDamageValue());

        second.discard();
        Zombie hidden = zombieBehind(helper, first, 1.0);
        BlockPos wall = BlockPos.containing(first.getX(), player.getEyeY(), first.getZ() + 0.6);
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        hidden.snapTo(first.getX(), first.getY(), wall.getZ() + 1.4);
        stab(player);
        helper.assertFalse(hurt(hidden), "a block must stop the stab");
        discard(first, beside, hidden);
        helper.succeed();
    }

    /** Inside 2 blocks stab and charge lose 40%, where vanilla's spear would miss. From 3 blocks out they land whole. */
    @GameTest(template = "empty")
    public static void theSpearIsWeakUpCloseButNeverMisses(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        chargedUp(player);
        for (double distance : new double[] {0.5, 3.0}) {
            float share = distance < 2.0 ? 0.6F : 1.0F;
            IronGolem golem = golemAt(helper, player, distance);
            stab(player);
            near(helper, 3.0F * share, lost(golem), "a stab at " + distance + " blocks");
            golem.discard();

            IronGolem charged = golemAt(helper, player, distance);
            startCharge(helper, player, SPRINT);
            chargeTick(player, player.getMainHandItem(), READY);
            near(helper, 6.0F * share, lost(charged), "a sprinting charge at " + distance + " blocks");
            player.stopUsingItem();
            charged.discard();
        }
        helper.succeed();
    }

    /**
     * Vanilla's iron charge: nothing for 0.6 seconds or at a walk, then 1 damage plus 0.95 for every block
     * per second, rounded down, and the same target only again after half a second.
     */
    @GameTest(template = "empty")
    public static void aChargeHurtsByHowFastItCloses(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack spear = player.getMainHandItem();
        IronGolem golem = golemAt(helper, player, 3.0);

        startCharge(helper, player, SPRINT);
        chargeTick(player, spear, 11);
        near(helper, 0.0, lost(golem), "a charge held for 0.55 seconds");
        chargeTick(player, spear, READY);
        near(helper, 6.0, lost(golem), "a sprinting charge");
        golem.damageCooldownTime = 0;
        chargeTick(player, spear, READY);
        near(helper, 6.0, lost(golem), "the same contact a tick later");

        startCharge(helper, player, WALK);
        golem.setHealth(golem.getMaxHealth());
        chargeTick(player, spear, READY);
        near(helper, 0.0, lost(golem), "a walking charge");

        startCharge(helper, player, SPRINT);
        golem.damageCooldownTime = 0;
        chargeTick(player, spear, READY);
        helper.runAfterDelay(CONTACT_TICKS, () -> {
            standAway(player, golem, 3.0); // It has dropped to the floor, and a mock player does not fall.
            golem.damageCooldownTime = 0;
            golem.setHealth(golem.getMaxHealth());
            chargeTick(player, spear, READY);
            near(helper, 6.0, lost(golem), "the same target half a second later");
            golem.discard();
            helper.succeed();
        });
    }

    /** Somebody running onto the point closes as fast as a charge would, and a teleport is not running. */
    @GameTest(template = "empty")
    public static void aTargetCanRunOntoThePoint(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        IronGolem golem = golemAt(helper, player, 3.0);
        golem.baseTick();
        // Up as well as away: at ground level it can land in a neighbouring test's wall and suffocate for 1 damage.
        golem.snapTo(golem.position().add(0.0, 20.0, 20.0));
        golem.baseTick();
        golem.snapTo(golem.position().add(0.0, -20.0, -20.0));
        golem.baseTick();
        startCharge(helper, player, 0.0);
        chargeTick(player, player.getMainHandItem(), READY);
        near(helper, 0.0, lost(golem), "a target that teleported in");

        golem.baseTick(); // An entity measures its own speed once a tick.
        golem.setPos(golem.position().add(0.0, 0.0, -SPRINT / 20.0));
        golem.baseTick();
        startCharge(helper, player, 0.0);
        chargeTick(player, player.getMainHandItem(), READY);
        near(helper, 6.0, lost(golem), "a target running at a standing spear");
        golem.discard();
        helper.succeed();
    }

    /** A holder who has stopped has no speed left, whatever their last move was. */
    @GameTest(template = "empty")
    public static void aStoppedHolderChargesNobody(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        startCharge(helper, player, SPRINT);
        IronGolem golem = golemAt(helper, player, 3.0);
        player.connection.handleClientTickEnd(ServerboundClientTickEndPacket.INSTANCE); // A tick without a move.
        chargeTick(player, player.getMainHandItem(), READY);
        near(helper, 0.0, lost(golem), "a charge that has been standing still");
        golem.discard();
        helper.succeed();
    }

    /** The stages drop off one after the other: unseat, then knock back, then damage. */
    @GameTest(template = "empty")
    public static void aChargeWearsDownInStages(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        chargeRider(helper, player, GALLOP, READY, true, true, true);
        chargeRider(helper, player, SPRINT, READY, false, true, true);
        chargeRider(helper, player, GALLOP, PAST_DISMOUNT, false, true, true);
        chargeRider(helper, player, GALLOP, PAST_KNOCKBACK, false, false, true);
        chargeRider(helper, player, GALLOP, PAST_DAMAGE, false, false, false);
        helper.succeed();
    }

    private static void chargeRider(GameTestHelper helper, ServerPlayer player, double speed, int held,
            boolean unseated, boolean shoved, boolean hurt) {
        Zombie rider = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, FAR_END);
        Pig mount = helper.spawnWithNoFreeWill(EntityTypes.PIG, FAR_END);
        rider.startRiding(mount, true, false);
        player.snapTo(rider.getX(), rider.getEyeY() - player.getEyeHeight(), rider.getZ() - 3.0);
        rider.setDeltaMovement(Vec3.ZERO);
        startCharge(helper, player, speed);
        chargeTick(player, player.getMainHandItem(), held);
        String when = " at " + speed + " blocks per second after " + held + " held ticks";
        helper.assertTrue(rider.isPassenger() != unseated, "unseating should be " + unseated + when);
        helper.assertTrue(rider.getDeltaMovement().z > 0.01 == shoved, "knockback should be " + shoved + when);
        helper.assertTrue(hurt(rider) == hurt, "damage should be " + hurt + when);
        player.stopUsingItem();
        discard(rider, mount);
    }

    /** From the saddle: the mount's speed is the holder's, and the mount is never in the way. */
    @GameTest(template = "empty")
    public static void aMountedChargeSparesTheMount(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        Horse horse = helper.spawn(EntityTypes.HORSE, new BlockPos(1, 2, 3));
        horse.setNoAi(true);
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE)); // Without one its rider steers nothing.
        helper.assertTrue(player.startRiding(horse, true, false), "the player should be on the horse");
        IronGolem golem = golemAt(helper, player, 3.0);
        startCharge(helper, player, GALLOP);
        chargeTick(player, player.getMainHandItem(), READY);
        near(helper, 12.0, lost(golem), "a galloping charge");
        helper.assertFalse(hurt(horse), "the holder's own horse must not be hurt");
        player.stopRiding();
        discard(horse, golem);
        helper.succeed();
    }

    /** The holder's own dog and teammates stand in line unharmed. A stranger's dog does not. */
    @GameTest(template = "empty")
    public static void petsAndTeammatesAreSpared(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        chargedUp(player);
        Wolf own = helper.spawnWithNoFreeWill(EntityTypes.WOLF, FAR_END);
        own.tame(player);
        standAway(player, own, 2.5);
        Wolf wild = helper.spawnWithNoFreeWill(EntityTypes.WOLF, FAR_END);
        wild.snapTo(own.position().add(0.0, 0.0, 0.8));
        stab(player);
        helper.assertFalse(hurt(own), "a holder's own dog must not be hurt");
        helper.assertTrue(hurt(wild), "a wild dog behind it must be");
        near(helper, 0.0, own.getDeltaMovement().z, "the shove on a holder's own dog");
        wild.setHealth(wild.getMaxHealth());
        wild.damageCooldownTime = 0;
        startCharge(helper, player, SPRINT);
        chargeTick(player, player.getMainHandItem(), READY);
        helper.assertTrue(!hurt(own) && hurt(wild), "a charge must spare the holder's dog and nobody else's");
        player.stopUsingItem();
        discard(own, wild);

        ServerPlayer mate = helper.makeMockServerPlayerInLevel();
        mate.snapTo(player.getX(), player.getY(), player.getZ() + 3.0);
        ItemStack spear = player.getMainHandItem();
        int wear = spear.getDamageValue();
        PlayerTeam team = helper.getLevel().getScoreboard().addPlayerTeam("spear_test");
        GameRules rules = helper.getLevel().getGameRules();
        boolean pvp = rules.get(GameRules.PVP);
        try {
            rules.set(GameRules.PVP, true, helper.getLevel().getServer());
            team.setAllowFriendlyFire(false);
            // Every mock player has the same name, so this puts both of them in it.
            helper.getLevel().getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
            stab(player);
            helper.assertTrue(spear.getDamageValue() == wear, "a teammate must not be touched");
            team.setAllowFriendlyFire(true);
            stab(player);
            helper.assertTrue(spear.getDamageValue() > wear, "with friendly fire on a teammate is a target");
            rules.set(GameRules.PVP, false, helper.getLevel().getServer());
            wear = spear.getDamageValue();
            stab(player);
            helper.assertTrue(spear.getDamageValue() == wear, "no player is a target while PvP is off");
        } finally {
            rules.set(GameRules.PVP, pvp, helper.getLevel().getServer());
            helper.getLevel().getScoreboard().removePlayerTeam(team);
        }
        helper.succeed();
    }

    /** A shield swallows the damage and gets no cooldown for it. The shove still lands, and costs 1 durability. */
    @GameTest(template = "empty")
    public static void aShieldBlocksTheStab(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        chargedUp(player);
        // A husk, because a zombie can catch fire in the sun while its shield comes up (#1290).
        Zombie husk = helper.spawnWithNoFreeWill(EntityTypes.HUSK, FAR_END);
        husk.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        husk.startUsingItem(InteractionHand.OFF_HAND);
        helper.runAfterDelay(8, () -> {
            standAway(player, husk, 3.0);
            husk.setYRot(180.0F);
            husk.setYHeadRot(180.0F);
            helper.assertTrue(husk.isBlocking(), "the husk should be blocking");
            stab(player);
            helper.assertFalse(hurt(husk), "a blocked stab must not hurt");
            helper.assertTrue(husk.getDeltaMovement().z > 0.01, "a blocked stab must still shove");
            helper.assertTrue(player.getMainHandItem().getDamageValue() == 1, "a blocked stab must cost 1 durability");
            helper.assertTrue(ToolLevel.of(player.getMainHandItem()).xp() == 0, "a blocked stab must earn no XP");
            husk.discard();
            helper.succeed();
        });
    }

    /** In the off hand only the charge works, with the spear's own reach, wear and modifiers. */
    @GameTest(template = "empty")
    public static void anOffHandSpearCharges(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack spear = player.getMainHandItem().copy();
        spear.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("sharpness"), 72)));
        float bonus = ((SpearItem) spear.getItem()).bonusDamage(spear);
        helper.assertTrue(bonus > 0.5F, "sharpness must add to the charge, got " + bonus);
        ItemStack longsword = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_LONGSWORD.get()), IRON);
        equip(player, longsword);
        SpearItem.updateAttacks(spear);
        player.setItemInHand(InteractionHand.OFF_HAND, spear);
        chargedUp(player);
        helper.assertFalse(stab(player), "a spear in the off hand must not stab");

        IronGolem golem = golemAt(helper, player, 4.2);
        move(player, SPRINT);
        helper.assertTrue(spear.use(helper.getLevel(), player, InteractionHand.OFF_HAND).consumesAction(),
                "a spear in the off hand must charge");
        chargeTick(player, spear, READY);
        near(helper, 6.0 + bonus, lost(golem), "an off-hand charge at 4.2 blocks");
        helper.assertTrue(spear.getDamageValue() == 1 && longsword.getDamageValue() == 0,
                "the spear must wear, not the longsword");
        golem.discard();
        helper.succeed();
    }

    /** A mob's melee range ignores the reach attribute, so a mob pays no close-range penalty either. */
    @GameTest(template = "empty")
    public static void aMobWithASpearIsNotPenalised(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 2, 3));
        zombie.setItemInHand(InteractionHand.MAIN_HAND, spear);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, new BlockPos(4, 2, 3));

        CombatHit hit = new CombatHit(helper.getLevel(), spear, zombie, golem,
                helper.getLevel().damageSources().mobAttack(zombie));
        near(helper, BLOW, ForgeweaveInnates.SPEAR_THRUST_SEAM.preHit(hit, BLOW, BLOW), "a zombie's thrust");
        zombie.discard();
        golem.discard();
        helper.succeed();
    }

    /** A hit that arrives through vanilla's own attack instead of the stab does not sweep either. */
    @GameTest(template = "empty")
    public static void theSpearNeverSweeps(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertFalse(spear(helper, player).canPerformAction(ItemAbilities.SWORD_SWEEP),
                "a spear must not answer SWORD_SWEEP");
        helper.succeed();
    }

    /** Running out leaves a Broken spear in the hand rather than nothing, and it neither stabs nor charges. */
    @GameTest(template = "empty")
    public static void aWornOutSpearBreaksButStays(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack spear = player.getMainHandItem();
        chargedUp(player);
        startCharge(helper, player, SPRINT);
        spear.hurtAndBreak(spear.getMaxDamage(), player, EquipmentSlot.MAINHAND);
        helper.assertTrue(player.getMainHandItem().is(ForgeweaveItems.TOOL_SPEAR.get()), "the spear must not be destroyed");
        helper.assertTrue(ToolItem.isBroken(spear), "a worn out spear must be Broken");

        IronGolem golem = golemAt(helper, player, 3.0);
        chargeTick(player, spear, READY);
        helper.assertFalse(player.isUsingItem(), "breaking must end the charge");
        helper.assertFalse(stab(player), "a Broken spear must not stab");
        helper.assertTrue(spear.use(helper.getLevel(), player, InteractionHand.MAIN_HAND)
                == InteractionResult.PASS, "a Broken spear must not charge");
        near(helper, 0.0, lost(golem), "a Broken spear's damage");

        ItemStack repaired = station(helper, player, spear, new ItemStack(Items.IRON_INGOT));
        helper.assertFalse(ToolItem.isBroken(repaired), "an iron ingot must repair an iron-bladed spear");
        golem.discard();
        helper.succeed();
    }

    /** The station work every tool gets: two modifiers go on, a harvest-only one does not, a blade swaps. */
    @GameTest(template = "empty")
    public static void modifiersAndPartSwapWorkAtTheStation(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);

        ItemStack hasted = station(helper, player, spear, new ItemStack(Items.REDSTONE));
        ItemStack sharpened = station(helper, player, hasted, new ItemStack(Items.QUARTZ));
        helper.assertTrue(ForgeweaveModifiers.entry(sharpened, id("haste")) != null
                        && ForgeweaveModifiers.entry(sharpened, id("sharpness")) != null,
                "haste and sharpness must both be on the spear, got " + ForgeweaveModifiers.of(sharpened));
        helper.assertTrue(stationOutput(helper, player, spear, new ItemStack(Items.TNT)).isEmpty(),
                "blasting is for harvest tools, so a spear must refuse TNT");

        ItemStack swapped = station(helper, player, sharpened,
                ToolAssembly.part(ForgeweaveItems.PART_KNIFE_BLADE.get(), "cobalt"));
        helper.assertTrue(id("cobalt").equals(swapped.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()).parts().get(1)),
                "the blade slot must now be cobalt");
        helper.assertTrue(ForgeweaveModifiers.of(swapped).equals(ForgeweaveModifiers.of(sharpened)),
                "modifiers must survive the swap");
        helper.succeed();
    }

    /** A kill pays the spear the damage it dealt, like every other melee weapon. */
    @GameTest(template = "empty")
    public static void aKillPaysTheSpearXp(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        chargedUp(player);
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, FAR_END);
        pig.setHealth(1.0F);
        standAway(player, pig, 3.0);

        stab(player);
        helper.assertTrue(pig.isDeadOrDying(), "the stab must kill the pig");
        int xp = ToolLevel.of(player.getMainHandItem()).xp();
        helper.assertTrue(xp == 3, "a 3-damage kill must pay 3 XP, got " + xp);
        helper.succeed();
    }

    /** Tags, the off hand, and the config family: the parts of "like the other melee weapons" that are data. */
    @GameTest(template = "empty")
    public static void theSpearIsAMeleeWeaponEverywhereElse(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        helper.assertTrue(spear.is(ItemTags.create(Identifier.parse("c:tools/spear"))) && spear.is(Tags.Items.MELEE_WEAPON_TOOLS)
                && spear.is(Tags.Items.TOOLS), "a spear belongs in c:tools/spear, c:tools/melee_weapon and c:tools");
        helper.assertTrue(spear.is(ItemTags.SHARP_WEAPON_ENCHANTABLE) && spear.is(ItemTags.DURABILITY_ENCHANTABLE),
                "a spear takes the sharp weapon and durability enchantments");
        helper.assertFalse(spear.is(ItemTags.SWORDS), "a spear is not a sword");

        // Right-click starts the charge.
        equip(player, spear);
        helper.assertTrue(spear.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).consumesAction()
                && player.getUseItem() == spear, "right click must start a charge");
        helper.assertFalse(ShieldDisablingGameTests.disablesShield(helper, spear.copy()),
                "a spear must not disable a shield the way an axe does");

        try {
            ForgeweaveConfig.MELEE_WEAPONS.set(false);
            helper.assertFalse(ContentFamilies.itemEnabled(ForgeweaveItems.TOOL_SPEAR.get()),
                    "with meleeWeapons off the spear must go too");
        } finally {
            ForgeweaveConfig.MELEE_WEAPONS.set(true);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- helpers

    /** Assembled at a plain Tool Station, which is half of what the first test proves. */
    private static ItemStack spear(GameTestHelper helper, Player player) {
        ItemStack spear = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SPEAR.get()), IRON);
        helper.assertTrue(spear.is(ForgeweaveItems.TOOL_SPEAR.get()), "the Tool Station should build a spear, got " + spear);
        return spear;
    }

    /** Main hand plus its attribute modifiers, which vanilla only applies on a living entity's tick. */
    private static void equip(Player player, ItemStack stack) {
        player.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND,
                (attribute, modifier) -> player.getAttribute(attribute).removeModifier(modifier.id()));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        if (stack.getItem() instanceof SpearItem) {
            SpearItem.updateAttacks(stack);
        }
        stack.forEachModifier(EquipmentSlot.MAINHAND,
                (attribute, modifier) -> player.getAttribute(attribute).addOrUpdateTransientModifier(modifier));
    }

    /** A golem whose hitbox starts {@code distance} blocks from the player's eye. */
    private static IronGolem golemAt(GameTestHelper helper, Player player, double distance) {
        IronGolem golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, FAR_END);
        standAway(player, golem, distance);
        return golem;
    }

    private static void standAway(Player player, Entity target, double distance) {
        Entity mover = player.isPassenger() ? player.getVehicle() : player;
        Vec3 spot = target.position().add(0.0, 0.0, -(distance + target.getBbWidth() / 2.0));
        mover.snapTo(spot.x, spot.y, spot.z);
        if (mover != player) {
            mover.positionRider(player);
        }
        if (target.getBbHeight() < player.getEyeHeight()) {
            // A short target: put the eye level with it, so the distance asked for is the distance measured.
            player.snapTo(spot.x, target.getY() + target.getBbHeight() / 2.0 - player.getEyeHeight(), spot.z);
        }
    }

    /** A survival player with an iron spear in the main hand, looking along +z. */
    private static ServerPlayer holder(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        equip(player, spear(helper, player));
        return player;
    }

    /** What the server does with the client's stab packet. */
    private static boolean stab(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        PiercingWeapon weapon = stack.get(DataComponents.PIERCING_WEAPON);
        if (weapon == null || player.cannotAttackWithItem(stack, 5)) {
            return false;
        }
        weapon.attack(player, EquipmentSlot.MAINHAND);
        return true;
    }

    /** One tick of a held spear, the way {@code LivingEntity} runs it. {@code held} starts at 0. */
    private static void chargeTick(ServerPlayer player, ItemStack stack, int held) {
        int remaining = EventHooks.onItemUseTick(player, stack, stack.getUseDuration(player) - held);
        stack.onUseTick(player.level(), player, remaining);
    }

    /** Fast enough that a stab is always ready: nobody ticks the mock player's cooldown. */
    private static void chargedUp(Player player) {
        player.getAttribute(Attributes.ATTACK_SPEED).addOrUpdateTransientModifier(new AttributeModifier(
                id("spear_test"), 100.0, AttributeModifier.Operation.ADD_VALUE));
    }

    /** What the server would have recorded of a holder running along +z. */
    private static void move(ServerPlayer player, double blocksPerSecond) {
        player.setKnownMovement(new Vec3(0.0, 0.0, blocksPerSecond / 20.0));
    }

    private static void startCharge(GameTestHelper helper, ServerPlayer player, double blocksPerSecond) {
        player.stopUsingItem();
        move(player, blocksPerSecond);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem(), "right click must start a charge");
    }

    private static Zombie zombieBehind(GameTestHelper helper, Entity front, double gap) {
        Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, FAR_END);
        zombie.snapTo(front.position().add(0.0, 0.0, gap));
        return zombie;
    }

    private static float lost(LivingEntity target) {
        return target.getMaxHealth() - target.getHealth();
    }

    private static boolean hurt(LivingEntity target) {
        return lost(target) > 0.0F;
    }

    private static void discard(Entity... entities) {
        for (Entity entity : entities) {
            entity.discard();
        }
    }

    private static ItemStack station(GameTestHelper helper, Player player, ItemStack tool, ItemStack input) {
        ItemStack output = stationOutput(helper, player, tool, input);
        helper.assertFalse(output.isEmpty(), "the Tool Station should accept " + input + " on " + tool);
        return output;
    }

    private static ItemStack stationOutput(GameTestHelper helper, Player player, ItemStack tool, ItemStack input) {
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION, ToolStationBlockEntity.class);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(ToolStationMenu.HEAD_SLOT, tool.copy());
        blockEntity.container().setItem(ToolStationMenu.BINDING_SLOT, input);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);
        menu.broadcastChanges();
        return menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
    }

    private static void near(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < TOLERANCE, what + " should be " + expected + ", got " + actual);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private SpearGameTests() {}
}
