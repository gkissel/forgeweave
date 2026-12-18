package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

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
 * Issue #1261's verification for the spear: what it assembles into, its reach, the close-range penalty
 * and charge bonus of its thrust, the absence of a sweep, and the station work every tool goes through
 * (modifiers, part swap, repair) ending with the XP it earns.
 *
 * <p>Blows land on an iron golem through {@code LivingEntity#hurt} with a real player-attack source, the
 * staging {@link KatanaGameTests} uses: 100 health and no armor, so the health lost is the damage dealt.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SpearGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final List<String> IRON = List.of("iron", "iron", "iron");
    private static final float BLOW = 10.0F;
    private static final float TOLERANCE = 0.01F;

    /** Iron blade: 4 attack + 0.5 flat, speed 1.8, and (204 + 50) x 0.85 + 60 durability. */
    @GameTest(template = "empty")
    public static void anIronSpearHasItsOwnStats(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);

        ToolStats.Stats stats = spear.get(ForgeweaveDataComponents.TOOL_STATS.get());
        helper.assertTrue(stats != null && stats.durability() == 276,
                "an iron spear should have 276 durability, got " + stats);
        near(helper, 4.5, ((ToolItem) spear.getItem()).attackDamage(spear), "attack damage");
        equip(player, spear);
        near(helper, 5.5, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage with the player's own 1");
        near(helper, 1.8, player.getAttributeValue(Attributes.ATTACK_SPEED), "attack speed");
        helper.succeed();
    }

    /**
     * The reach is the vanilla attribute, read here the way the server checks an attack packet
     * ({@code Player#canInteractWithEntity}). A golem 4 blocks out is hittable with a spear and not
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
        helper.assertFalse(player.canInteractWithEntity(golem.getBoundingBox(), 0.0), "a broadsword must not reach 4 blocks");

        equip(player, spear);
        near(helper, 3.0 + SpearItem.REACH_BONUS, player.entityInteractionRange(), "a spear's reach");
        helper.assertTrue(player.canInteractWithEntity(golem.getBoundingBox(), 0.0), "a spear must reach 4 blocks");
        helper.assertTrue(player.blockInteractionRange() == 4.5, "mining reach is not the spear's business");

        ItemStack farReach = spear.copy();
        farReach.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("far_reach"), 1)));
        equip(player, farReach);
        helper.assertTrue(player.entityInteractionRange() > 3.0 + SpearItem.REACH_BONUS,
                "Far Reach must add to the spear's reach, not replace it");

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

    /** Inside 2 blocks the blow loses 40%; from 3 blocks out it lands whole. */
    @GameTest(template = "empty")
    public static void theThrustIsWeakUpClose(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        equip(player, spear(helper, player));

        IronGolem near = golemAt(helper, player, 1.0);
        near(helper, BLOW * 0.6F, strike(near, player), "a blow at 1 block");
        near.discard();
        IronGolem far = golemAt(helper, player, 3.0);
        near(helper, BLOW, strike(far, player), "a blow at 3 blocks");
        far.discard();
        helper.succeed();
    }

    /** 25% more on a charge: sprinting, and not on a swing that was not fully charged. */
    @GameTest(template = "empty")
    public static void aSprintingThrustHitsHarder(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        equip(player, spear);
        IronGolem golem = golemAt(helper, player, 3.0);

        player.setSprinting(true);
        near(helper, BLOW * 1.25F, strike(golem, player), "a sprinting blow");
        CombatHit spam = new CombatHit(helper.getLevel(), spear, player, golem, playerAttack(player), 0.5F);
        near(helper, BLOW, ForgeweaveInnates.SPEAR_THRUST_SEAM.preHit(spam, BLOW, BLOW), "an uncharged sprinting blow");
        player.setSprinting(false);
        near(helper, BLOW, strike(golem, player), "a standing blow");
        golem.discard();
        helper.succeed();
    }

    /** The mounted half of the charge: a moving horse pays, a standing one does not. */
    @GameTest(template = "empty")
    public static void aMountedThrustNeedsAMovingMount(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ItemStack spear = spear(helper, player);
        equip(player, spear);
        Horse horse = helper.spawn(EntityType.HORSE, new BlockPos(1, 2, 3));
        horse.setNoAi(true);
        helper.assertTrue(player.startRiding(horse, true), "the player should be on the horse");
        IronGolem golem = golemAt(helper, player, 3.0);
        CombatHit hit = new CombatHit(helper.getLevel(), spear, player, golem, playerAttack(player));

        horse.setDeltaMovement(Vec3.ZERO);
        near(helper, BLOW, ForgeweaveInnates.SPEAR_THRUST_SEAM.preHit(hit, BLOW, BLOW), "a blow from a standing horse");
        horse.setDeltaMovement(0.3, 0.0, 0.0);
        near(helper, BLOW * 1.25F, ForgeweaveInnates.SPEAR_THRUST_SEAM.preHit(hit, BLOW, BLOW),
                "a blow from a moving horse");

        player.stopRiding();
        horse.discard();
        golem.discard();
        helper.succeed();
    }

    /** A mob's melee range ignores the reach attribute, so a mob pays no close-range penalty either. */
    @GameTest(template = "empty")
    public static void aMobWithASpearIsNotPenalised(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
        zombie.setItemInHand(InteractionHand.MAIN_HAND, spear);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(4, 2, 3));

        CombatHit hit = new CombatHit(helper.getLevel(), spear, zombie, golem,
                helper.getLevel().damageSources().mobAttack(zombie));
        near(helper, BLOW, ForgeweaveInnates.SPEAR_THRUST_SEAM.preHit(hit, BLOW, BLOW), "a zombie's thrust");
        zombie.discard();
        golem.discard();
        helper.succeed();
    }

    /** One target at a time: no vanilla sweep ability, and nothing of Forgeweave's own beside it. */
    @GameTest(template = "empty")
    public static void theThrustNeverSweeps(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        equip(player, spear);
        helper.assertFalse(spear.canPerformAction(ItemAbilities.SWORD_SWEEP), "a spear must not answer SWORD_SWEEP");

        IronGolem target = golemAt(helper, player, 3.0);
        LivingEntity bystander = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 1));
        bystander.moveTo(target.position().add(1.2, 0.0, 0.0));
        strike(target, player);
        helper.assertTrue(bystander.getHealth() == bystander.getMaxHealth(), "a bystander must not be hit");
        target.discard();
        bystander.discard();
        helper.succeed();
    }

    /** A hit costs 1 durability, and running out leaves a Broken spear in the hand rather than nothing. */
    @GameTest(template = "empty")
    public static void aWornOutSpearBreaksButStays(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, spear);
        IronGolem golem = golemAt(helper, player, 3.0);

        spear.getItem().postHurtEnemy(spear, golem, player);
        helper.assertTrue(spear.getDamageValue() == 1, "a hit must cost 1 durability, got " + spear.getDamageValue());
        spear.hurtAndBreak(spear.getMaxDamage(), player, EquipmentSlot.MAINHAND);
        helper.assertTrue(player.getMainHandItem().is(ForgeweaveItems.TOOL_SPEAR.get()), "the spear must not be destroyed");
        helper.assertTrue(ToolItem.isBroken(spear), "a worn out spear must be Broken");
        helper.assertFalse(spear.getItem().hurtEnemy(spear, golem, player), "a Broken spear must not land a blow");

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
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ItemStack spear = spear(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, spear);
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 1));
        standAway(player, pig, 3.0);

        pig.hurt(playerAttack(player), BLOW);
        helper.assertTrue(ToolLevel.of(spear).xp() == (int) BLOW,
                "a 10-damage kill must pay 10 XP, got " + ToolLevel.of(spear).xp());
        helper.succeed();
    }

    /** Tags, the off hand, and the config family: the parts of "like the other melee weapons" that are data. */
    @GameTest(template = "empty")
    public static void theSpearIsAMeleeWeaponEverywhereElse(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = spear(helper, player);
        helper.assertTrue(spear.is(Tags.Items.TOOLS_SPEAR) && spear.is(Tags.Items.MELEE_WEAPON_TOOLS)
                && spear.is(Tags.Items.TOOLS), "a spear belongs in c:tools/spear, c:tools/melee_weapon and c:tools");
        helper.assertTrue(spear.is(ItemTags.SHARP_WEAPON_ENCHANTABLE) && spear.is(ItemTags.DURABILITY_ENCHANTABLE),
                "a spear takes the sharp weapon and durability enchantments");
        helper.assertFalse(spear.is(ItemTags.SWORDS), "a spear is not a sword");

        // Right-click does nothing, so a shield, torch or bow in the other hand still gets the click.
        player.setItemInHand(InteractionHand.MAIN_HAND, spear);
        helper.assertTrue(spear.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult()
                == InteractionResult.PASS, "a spear must pass its right-click on to the off hand");
        helper.assertFalse(spear.canDisableShield(new ItemStack(Items.SHIELD), player, player),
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
        stack.forEachModifier(EquipmentSlot.MAINHAND,
                (attribute, modifier) -> player.getAttribute(attribute).addOrUpdateTransientModifier(modifier));
    }

    /** A golem whose hitbox starts {@code distance} blocks from the player's eye. */
    private static IronGolem golemAt(GameTestHelper helper, Player player, double distance) {
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(3, 2, 3));
        standAway(player, golem, distance);
        return golem;
    }

    private static void standAway(Player player, Entity target, double distance) {
        Entity mover = player.isPassenger() ? player.getVehicle() : player;
        Vec3 spot = target.position().add(0.0, 0.0, -(distance + target.getBbWidth() / 2.0));
        mover.moveTo(spot.x, spot.y, spot.z);
        if (mover != player) {
            mover.positionRider(player);
        }
        if (target.getBbHeight() < player.getEyeHeight()) {
            // A short target: put the eye level with it, so the distance asked for is the distance measured.
            player.moveTo(spot.x, target.getY() + target.getBbHeight() / 2.0 - player.getEyeHeight(), spot.z);
        }
    }

    private static DamageSource playerAttack(Player player) {
        return player.level().damageSources().playerAttack(player);
    }

    /** One {@link #BLOW}, and the health it cost. */
    private static float strike(LivingEntity target, Player player) {
        target.setHealth(target.getMaxHealth());
        target.invulnerableTime = 0;
        target.hurt(playerAttack(player), BLOW);
        return target.getMaxHealth() - target.getHealth();
    }

    private static ItemStack station(GameTestHelper helper, Player player, ItemStack tool, ItemStack input) {
        ItemStack output = stationOutput(helper, player, tool, input);
        helper.assertFalse(output.isEmpty(), "the Tool Station should accept " + input + " on " + tool);
        return output;
    }

    private static ItemStack stationOutput(GameTestHelper helper, Player player, ItemStack tool, ItemStack input) {
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION);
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

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private SpearGameTests() {}
}
