package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.entity.ThrownAmmoEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * Issue #1713: a Tool Station arrow earns the damage it dealt, on the kill, like the sword and the
 * shuriken (docs/SCOPE.md D-M7-4). The XP goes to the arrows it was shot from. An unmatched arrow or
 * shuriken stays in the ground.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ArrowLevelingGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    /** A slot out of both hands, where most players keep their arrows. */
    private static final int PACK_SLOT = 20;

    private static ServerPlayer shooter(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)), 0.0F, 20.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHORTBOW.get()), List.of("wood", "wood", "string")));
        return player;
    }

    private static ItemStack arrows(GameTestHelper helper, ServerPlayer player) {
        return ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("wood", "wood", "feather"));
    }

    private static Pig pig(GameTestHelper helper) {
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(2, 2, 5));
        pig.setNoAi(true);
        pig.setNoGravity(true);
        return pig;
    }

    /** Draws the held bow for {@code ticks}, or throws the held shuriken, and hands back what flies. */
    private static AbstractArrow loose(GameTestHelper helper, ServerPlayer player, int ticks) {
        ItemStack held = player.getMainHandItem();
        AABB near = new AABB(player.position(), player.position()).inflate(4.0);
        List<AbstractArrow> shot = SpawnCapture.spawnedDuring(helper, AbstractArrow.class, near, () -> {
            if (held.is(ForgeweaveItems.TOOL_SHURIKEN.get())) {
                held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
                return;
            }
            player.startUsingItem(InteractionHand.MAIN_HAND);
            held.getItem().releaseUsing(held, helper.getLevel(), player, held.getUseDuration(player) - ticks);
            player.stopUsingItem();
        });
        helper.assertTrue(shot.size() == 1, "expected one projectile, got " + shot.size());
        return shot.getFirst();
    }

    /** A real shot, taken out of the air so the test can land it with {@link #hit}. */
    private static AbstractArrow caught(GameTestHelper helper, ServerPlayer player) {
        AbstractArrow arrow = loose(helper, player, 12);
        arrow.discard();
        return arrow;
    }

    private static void hit(GameTestHelper helper, ServerPlayer player, AbstractArrow arrow, Pig target, float damage) {
        target.invulnerableTime = 0;
        target.hurt(helper.getLevel().damageSources().arrow(arrow, player), damage);
    }

    private static void expectXp(GameTestHelper helper, ItemStack stack, int xp, String what) {
        helper.assertTrue(ToolLevel.of(stack).equals(new ToolLevel(0, xp, 0)),
                what + ": expected " + xp + " XP, got " + ToolLevel.of(stack));
    }

    /** The whole way: bow, flight, kill. Eleven of twelve ticks lands 3 and no random crit damage. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aShotThatKillsPaysTheArrowsAndTheBow(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack arrows = arrows(helper, player);
        player.getInventory().setItem(PACK_SLOT, arrows);
        Pig pig = pig(helper);
        pig.setHealth(1.0F);
        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, pig))
                .thenExecute(() -> loose(helper, player, 11))
                .thenWaitUntil(() -> helper.assertTrue(pig.isDeadOrDying(), "the arrow has not killed the pig yet"))
                .thenExecute(() -> {
                    expectXp(helper, arrows, 3, "the arrows in the pack get round(3)");
                    helper.assertTrue(ToolLevel.of(player.getMainHandItem()).xp() > 0, "and the bow its own XP for the draw");
                })
                .thenSucceed();
    }

    /**
     * A hit that does not kill pays when the target dies, whatever kills it. Here the arrow was the last
     * one, flew through a save, and its Empty stack is in another slot by then.
     */
    @GameTest(template = "empty")
    public static void theLastArrowIsPaidWhenItsTargetDies(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack arrows = arrows(helper, player);
        arrows.setDamageValue(arrows.getMaxDamage() - AmmoToolItem.DURABILITY_PER_AMMO);
        player.getInventory().setItem(PACK_SLOT, arrows);
        CompoundTag saved = caught(helper, player).saveWithoutId(new CompoundTag());
        AbstractArrow arrow = ForgeweaveEntities.ARROW.get().create(helper.getLevel());
        arrow.load(saved);
        helper.assertTrue(ToolItem.isBroken(arrows), "that was the last arrow");

        Pig pig = pig(helper);
        hit(helper, player, arrow, pig, 4.0F);
        expectXp(helper, arrows, 0, "nothing while the pig lives");
        player.getInventory().setItem(PACK_SLOT, ItemStack.EMPTY);
        player.getInventory().setItem(PACK_SLOT + 1, arrows);
        pig.invulnerableTime = 0;
        pig.hurt(helper.getLevel().damageSources().generic(), 100.0F);
        expectXp(helper, arrows, 4, "its own 4 when something else finishes the pig");
        helper.succeed();
    }

    /** One arrow through two targets earns both, and only for the arrows it came from, not their twins in hand. */
    @GameTest(template = "empty")
    public static void theArrowsThatWereShotEarnForEveryTarget(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack arrows = arrows(helper, player);
        ItemStack twins = arrows(helper, player);
        player.getInventory().setItem(PACK_SLOT, arrows);
        AbstractArrow arrow = caught(helper, player);
        player.setItemInHand(InteractionHand.OFF_HAND, twins);
        for (int target = 0; target < 2; target++) {
            Pig pig = pig(helper);
            hit(helper, player, arrow, pig, 12.0F);
            helper.assertTrue(pig.isDeadOrDying(), "12 damage must kill a pig");
        }
        expectXp(helper, arrows, 24, "two kills of 12");
        expectXp(helper, twins, 0, "arrows of the same materials that were not shot");
        helper.succeed();
    }

    /** Arrows in a chest, thrown away or lost with their owner earn nothing, and the arrow in the air does not either. */
    @GameTest(template = "empty")
    public static void arrowsTheShooterDoesNotCarryEarnNothing(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack arrows = arrows(helper, player);
        player.getInventory().setItem(PACK_SLOT, arrows);
        AbstractArrow arrow = caught(helper, player);
        player.getInventory().setItem(PACK_SLOT, ItemStack.EMPTY);
        hit(helper, player, arrow, pig(helper), 12.0F);
        Pig hurt = pig(helper);
        hit(helper, player, arrow, hurt, 4.0F);
        hurt.invulnerableTime = 0;
        hurt.hurt(helper.getLevel().damageSources().generic(), 100.0F);
        expectXp(helper, arrows, 0, "arrows out of reach");
        expectXp(helper, arrow.getWeaponItem(), 0, "the arrow in the air");
        helper.succeed();
    }

    /** A level is one more slot, and the Tool Station takes a modifier into it. */
    @GameTest(template = "empty")
    public static void aLevelGivesArrowsASlotToSpend(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack arrows = filled(helper, player, arrows(helper, player));
        arrows.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(0, 499, 0));
        player.getInventory().setItem(PACK_SLOT, arrows);
        hit(helper, player, caught(helper, player), pig(helper), 12.0F);
        helper.assertTrue(ToolLevel.of(arrows).equals(new ToolLevel(1, 11, 1)),
                "499 + 12 XP must be level 1 with 11 over, got " + ToolLevel.of(arrows));
        helper.assertTrue(ForgeweaveModifiers.freeSlots(arrows) == 1, "one slot, got " + ForgeweaveModifiers.freeSlots(arrows));
        ItemStack spent = ModifierGameTests.applyReagent(helper, player, STATION, arrows, new ItemStack(Items.TURTLE_SCUTE));
        helper.assertTrue(ForgeweaveModifiers.of(spent).size() == 4 && ForgeweaveModifiers.freeSlots(spent) == 0,
                "the station must take a fourth modifier, got " + ForgeweaveModifiers.of(spent));
        helper.succeed();
    }

    private static ItemStack filled(GameTestHelper helper, ServerPlayer player, ItemStack tool) {
        for (ItemStack reagent : List.of(new ItemStack(Items.MAGMA_CREAM), new ItemStack(Items.DIAMOND),
                new ItemStack(Items.ECHO_SHARD))) {
            tool = ModifierGameTests.applyReagent(helper, player, STATION, tool, reagent);
        }
        helper.assertTrue(ForgeweaveModifiers.freeSlots(tool) == 0, "three modifiers fill the slots, got "
                + ForgeweaveModifiers.freeSlots(tool) + " free");
        return tool;
    }

    /** The arrow and the shuriken, each with a level and a fourth modifier in the slot it gave. */
    private static List<ItemStack> leveled(GameTestHelper helper, ServerPlayer player) {
        ItemStack shuriken = ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHURIKEN.get()), List.of("wood", "wood", "wood", "wood"));
        return List.of(arrows(helper, player), shuriken).stream().map(made -> {
            ItemStack stack = filled(helper, player, made);
            stack.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), new ToolLevel(1, 40, 1));
            return ModifierGameTests.applyReagent(helper, player, STATION, stack, new ItemStack(Items.TURTLE_SCUTE));
        }).toList();
    }

    /** One shot or throw from {@code stack}, come to rest. The inventory is empty afterwards. */
    private static AbstractArrow landed(GameTestHelper helper, ServerPlayer player, ItemStack bow, ItemStack stack) {
        player.getInventory().clearContent();
        if (stack.is(ForgeweaveItems.TOOL_SHURIKEN.get())) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        } else {
            player.setItemInHand(InteractionHand.MAIN_HAND, bow);
            player.getInventory().setItem(PACK_SLOT, stack);
        }
        AbstractArrow projectile = loose(helper, player, 12);
        player.getInventory().clearContent();
        projectile.setNoPhysics(true); // as good as stuck in a block for a pickup
        return projectile;
    }

    private static void expectStays(GameTestHelper helper, ServerPlayer player, AbstractArrow projectile, ItemStack carried,
            String what) {
        ItemStack before = carried.copy();
        player.getInventory().clearContent();
        player.getInventory().setItem(PACK_SLOT, carried);
        projectile.playerTouch(player);
        helper.assertFalse(projectile.isRemoved(), what + ": the projectile must stay");
        helper.assertTrue(ItemStack.matches(carried, before), what + ": the carried stack must not change, got " + carried);
        player.getInventory().setItem(PACK_SLOT, ItemStack.EMPTY);
        helper.assertTrue(player.getInventory().isEmpty(), what + ": the player must get no item");
    }

    private static void expectTopsUp(GameTestHelper helper, ServerPlayer player, AbstractArrow projectile, ItemStack carried,
            int ammo, String what) {
        player.getInventory().clearContent();
        player.getInventory().setItem(PACK_SLOT, carried);
        projectile.playerTouch(player);
        helper.assertTrue(projectile.isRemoved(), what + ": the projectile must be picked up");
        helper.assertTrue(AmmoToolItem.currentAmmo(carried) == ammo,
                what + ": expected " + ammo + " ammo, got " + AmmoToolItem.currentAmmo(carried));
        player.getInventory().setItem(PACK_SLOT, ItemStack.EMPTY);
        helper.assertTrue(player.getInventory().isEmpty(), what + ": the player must get nothing else");
    }

    /** An unmatched projectile stays in the ground. */
    @GameTest(template = "empty")
    public static void anUnmatchedArrowStaysInTheGround(GameTestHelper helper) {
        staysWhenUnmatched(helper, 0);
    }

    @GameTest(template = "empty")
    public static void anUnmatchedShurikenStaysInTheGround(GameTestHelper helper) {
        staysWhenUnmatched(helper, 1);
    }

    private static void staysWhenUnmatched(GameTestHelper helper, int kind) {
        ServerPlayer player = shooter(helper);
        ItemStack bow = player.getMainHandItem();
        ItemStack stack = leveled(helper, player).get(kind);
        ItemStack other = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("wood", "iron", "feather"));
        other.setDamageValue(20);
        AbstractArrow projectile = landed(helper, player, bow, stack);
        expectStays(helper, player, projectile, ItemStack.EMPTY, stack + " with no match");
        expectStays(helper, player, projectile, other, stack + " and other materials");
        helper.succeed();
    }

    /** So does one whose stack has no room, until it has. */
    @GameTest(template = "empty")
    public static void aFullStackTakesNoArrow(GameTestHelper helper) {
        staysWithoutRoom(helper, 0);
    }

    @GameTest(template = "empty")
    public static void aFullStackTakesNoShuriken(GameTestHelper helper) {
        staysWithoutRoom(helper, 1);
    }

    private static void staysWithoutRoom(GameTestHelper helper, int kind) {
        ServerPlayer player = shooter(helper);
        ItemStack bow = player.getMainHandItem();
        ItemStack stack = leveled(helper, player).get(kind);
        AbstractArrow projectile = landed(helper, player, bow, stack);
        int worn = stack.getDamageValue();
        stack.setDamageValue(0);
        expectStays(helper, player, projectile, stack, stack + " with no room");
        stack.setDamageValue(worn);
        expectTopsUp(helper, player, projectile, stack, AmmoToolItem.maxAmmo(stack), stack + " with room");
        helper.assertTrue(ToolLevel.of(stack).equals(new ToolLevel(1, 40, 1)) && ForgeweaveModifiers.of(stack).size() == 4,
                "and it keeps its level and modifiers, got " + stack.getComponentsPatch());
        helper.succeed();
    }

    /** An Empty stack is still a match, and so is another player's stack of the same materials. */
    @GameTest(template = "empty")
    public static void anEmptyOrAnotherPlayersStackTakesTheProjectile(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack bow = player.getMainHandItem();
        ServerPlayer finder = shooter(helper);
        for (ItemStack stack : leveled(helper, player)) {
            stack.setDamageValue(stack.getMaxDamage() - AmmoToolItem.DURABILITY_PER_AMMO);
            AbstractArrow last = landed(helper, player, bow, stack);
            helper.assertTrue(ToolItem.isBroken(stack), "that was the last shot of " + stack);
            expectTopsUp(helper, player, last, stack, 1, stack + " Empty");
            helper.assertFalse(ToolItem.isBroken(stack), "one shot makes the stack usable again");

            AbstractArrow projectile = landed(helper, player, bow, stack);
            ItemStack theirs = stack.copy();
            theirs.remove(ForgeweaveDataComponents.BROKEN.get());
            theirs.remove(ForgeweaveDataComponents.TOOL_LEVEL.get());
            theirs.setDamageValue(theirs.getMaxDamage() - AmmoToolItem.DURABILITY_PER_AMMO);
            expectTopsUp(helper, finder, projectile, theirs, 2, stack + " found by another player");
            helper.assertFalse(theirs.has(ForgeweaveDataComponents.TOOL_LEVEL.get()), "which brings no level along");
        }
        helper.succeed();
    }

    /** A projectile that bounces off something it cannot hurt falls on. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aBouncedArrowStaysInTheWorld(GameTestHelper helper) {
        staysAfterABounce(helper, 0);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aBouncedShurikenStaysInTheWorld(GameTestHelper helper) {
        staysAfterABounce(helper, 1);
    }

    private static void staysAfterABounce(GameTestHelper helper, int kind) {
        ServerPlayer player = shooter(helper);
        ItemStack bow = player.getMainHandItem();
        ItemStack stack = leveled(helper, player).get(kind);
        Pig pig = pig(helper);
        pig.setInvulnerable(true);
        helper.startSequence()
                .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, pig))
                .thenExecute(() -> {
                    AbstractArrow projectile = landed(helper, player, bow, stack);
                    projectile.setNoPhysics(false);
                    projectile.setNoGravity(true);
                    // A projectile hits a mob 0.3 blocks outside its box.
                    projectile.setPos(pig.getX(), pig.getY() + 0.4, pig.getBoundingBox().minZ - 0.301);
                    projectile.setDeltaMovement(0.0, 0.0, 0.002);
                    List<ItemEntity> dropped = SpawnCapture.spawnedDuring(helper, ItemEntity.class,
                            pig.getBoundingBox().inflate(3.0), projectile::tick);
                    helper.assertTrue(projectile.getDeltaMovement().z < 0.0, stack + " must have bounced off the pig");
                    helper.assertTrue(dropped.isEmpty(), stack + " must stay as it is, got " + dropped);
                    helper.assertFalse(projectile.isRemoved(), stack + " must still be there");
                    projectile.discard();
                })
                .thenSucceed();
    }

    /** A shot that costs nothing gives nothing back. */
    @GameTest(template = "empty")
    public static void aShotThatSpentNothingGivesNothingBack(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack bow = player.getMainHandItem();
        ItemStack wool = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("wood", "wood", "wool"));
        ItemStack shuriken = leveled(helper, player).getLast();
        int saved = 0;
        for (int shot = 0; shot < 80; shot++) { // no save in 80 shots at one in four: 1 in 10 billion
            wool.setDamageValue(AmmoToolItem.DURABILITY_PER_AMMO);
            bow.setDamageValue(0);
            AbstractArrow arrow = landed(helper, player, bow, wool);
            boolean free = wool.getDamageValue() == AmmoToolItem.DURABILITY_PER_AMMO;
            helper.assertTrue(AmmoToolItem.currentAmmo(arrow.getPickupItemStackOrigin()) == (free ? 0 : 1),
                    "a " + (free ? "free" : "paid") + " arrow carries " + arrow.getPickupItemStackOrigin());
            if (free) {
                saved++;
                expectNothing(helper, player, arrow, wool);
            }
            arrow.discard();
        }
        helper.assertTrue(saved > 0, "a wool fletching must save an arrow in 80 shots");
        player.setGameMode(GameType.CREATIVE);
        for (ItemStack stack : List.of(wool, shuriken)) {
            stack.setDamageValue(AmmoToolItem.DURABILITY_PER_AMMO);
            AbstractArrow projectile = landed(helper, player, bow, stack);
            helper.assertTrue(AmmoToolItem.currentAmmo(projectile instanceof ThrownAmmoEntity thrown
                            ? thrown.ammo() : projectile.getPickupItemStackOrigin()) == 0,
                    "a creative shot costs nothing and carries nothing");
            projectile.discard();
        }
        helper.succeed();
    }

    /** The points of a stack of arrows and of what it shot add up, with traits that change the price of a shot. */
    @GameTest(template = "empty")
    public static void anArrowCarriesWhatTheStackPaid(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack bow = player.getMainHandItem();
        ItemStack arrows = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("wood", "wood", "feather"));
        for (String trait : List.of("dense", "duritos")) {
            arrows.set(ForgeweaveDataComponents.TRAITS.get(), List.of(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, trait)));
            for (int points = AmmoToolItem.DURABILITY_PER_AMMO; points < 3 * AmmoToolItem.DURABILITY_PER_AMMO; points++) {
                arrows.remove(ForgeweaveDataComponents.BROKEN.get());
                arrows.setDamageValue(arrows.getMaxDamage() - points);
                bow.setDamageValue(0);
                AbstractArrow arrow = landed(helper, player, bow, arrows);
                int carried = AmmoToolItem.points(arrow.getPickupItemStackOrigin());
                helper.assertValueEqual(carried + AmmoToolItem.points(arrows), points, "points in all, with " + trait);
                if (carried > 0) {
                    player.getInventory().clearContent();
                    player.getInventory().setItem(PACK_SLOT, arrows);
                    arrow.playerTouch(player);
                    helper.assertValueEqual(AmmoToolItem.points(arrows), points, "points after picking it up, with " + trait);
                }
                arrow.discard();
            }
        }
        helper.succeed();
    }

    private static void expectNothing(GameTestHelper helper, ServerPlayer player, AbstractArrow arrow, ItemStack stack) {
        expectStays(helper, player, arrow, stack, "a free arrow");
        arrow.setOwner(player);
        helper.assertTrue(arrow.pickup == AbstractArrow.Pickup.ALLOWED, "it can be picked up now");
        expectTopsUp(helper, player, arrow, stack, AmmoToolItem.currentAmmo(stack), "a free arrow picked up");
    }

    /** A punch is a melee hit, also with a stack that was never shot or thrown. */
    @GameTest(template = "empty")
    public static void aPunchWithTheStackEarnsXp(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack shuriken = ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHURIKEN.get()), List.of("wood", "wood", "wood", "wood"));
        for (ItemStack stack : List.of(arrows(helper, player), shuriken)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            Pig pig = pig(helper);
            pig.hurt(helper.getLevel().damageSources().playerAttack(player), 4.0F);
            expectXp(helper, stack, 0, "nothing while the pig lives");
            pig.invulnerableTime = 0;
            pig.hurt(helper.getLevel().damageSources().playerAttack(player), 12.0F);
            expectXp(helper, stack, 16, "both punches with " + stack);
        }
        helper.succeed();
    }

    /** With leveling off, or the classic preset on, a kill writes nothing. An earned slot stays. */
    @GameTest(template = "empty")
    public static void levelingOffPaysArrowsNothing(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack arrows = arrows(helper, player);
        player.getInventory().setItem(PACK_SLOT, arrows);
        for (ModConfigSpec.BooleanValue flag : List.of(ForgeweaveConfig.TOOL_LEVELING, ForgeweaveConfig.CLASSIC)) {
            boolean original = flag.get();
            flag.set(flag == ForgeweaveConfig.CLASSIC);
            try {
                hit(helper, player, caught(helper, player), pig(helper), 12.0F);
                helper.assertFalse(arrows.has(ForgeweaveDataComponents.TOOL_LEVEL.get()), "no XP with " + flag.getPath());
            } finally {
                flag.set(original);
            }
        }
        hit(helper, player, caught(helper, player), pig(helper), 12.0F);
        expectXp(helper, arrows, 12, "and it pays again once leveling is back");
        helper.succeed();
    }

    private ArrowLevelingGameTests() {}
}
