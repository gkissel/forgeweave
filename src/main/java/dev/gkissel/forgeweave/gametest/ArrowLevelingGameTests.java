package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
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
 * shuriken (docs/SCOPE.md D-M7-4). The XP goes to the arrows it was shot from, and no arrow picked up
 * afterwards brings a second copy of their level or of the slots it gave.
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

    /**
     * An arrow that goes back to its stack leaves the level alone. One that cannot, because the stack is in
     * a chest or full, is a stack of its own with no level, no id, and no modifier it has no slot for. The
     * same for a shuriken.
     */
    @GameTest(template = "empty")
    public static void pickingUpAnArrowCopiesNoLevelAndNoSlot(GameTestHelper helper) {
        ServerPlayer player = shooter(helper);
        ItemStack bow = player.getMainHandItem();
        ItemStack shuriken = ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHURIKEN.get()), List.of("wood", "wood", "wood", "wood"));
        ToolLevel level = new ToolLevel(1, 40, 1);
        for (ItemStack made : List.of(arrows(helper, player), shuriken)) {
            ItemStack stack = filled(helper, player, made);
            stack.set(ForgeweaveDataComponents.TOOL_LEVEL.get(), level);
            stack = ModifierGameTests.applyReagent(helper, player, STATION, stack, new ItemStack(Items.TURTLE_SCUTE));
            stack.set(ForgeweaveDataComponents.TOOL_ID.get(), UUID.randomUUID());
            boolean thrown = stack.is(ForgeweaveItems.TOOL_SHURIKEN.get());
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, thrown ? stack : bow);
            if (!thrown) {
                player.getInventory().setItem(PACK_SLOT, stack);
            }

            pickUp(helper, player, loose(helper, player, 12));
            helper.assertTrue(stack.getDamageValue() == 0 && ToolLevel.of(stack).equals(level) && count(player, stack) == 1,
                    stack + " must take its own back and keep " + level + ", got " + ToolLevel.of(stack));

            AbstractArrow projectile = loose(helper, player, 12);
            player.getInventory().clearContent();
            pickUp(helper, player, projectile);
            assertLoose(helper, player, stack);

            player.setItemInHand(InteractionHand.MAIN_HAND, thrown ? stack : bow);
            projectile = loose(helper, player, 12, stack);
            player.getInventory().clearContent();
            stack.setDamageValue(0);
            player.getInventory().setItem(PACK_SLOT, stack);
            pickUp(helper, player, projectile);
            player.getInventory().setItem(PACK_SLOT, ItemStack.EMPTY);
            assertLoose(helper, player, stack);
            helper.assertTrue(ToolLevel.of(stack).equals(level) && ForgeweaveModifiers.of(stack).size() == 4,
                    "the stack itself keeps everything, got " + ToolLevel.of(stack));
        }
        helper.succeed();
    }

    private static AbstractArrow loose(GameTestHelper helper, ServerPlayer player, int ticks, ItemStack ammo) {
        if (ammo != player.getMainHandItem()) {
            player.getInventory().setItem(PACK_SLOT, ammo);
        }
        return loose(helper, player, ticks);
    }

    private static void pickUp(GameTestHelper helper, ServerPlayer player, AbstractArrow arrow) {
        arrow.setNoPhysics(true); // as good as stuck in a block for a pickup
        arrow.playerTouch(player);
        helper.assertTrue(arrow.isRemoved(), "the player must be able to pick up " + arrow);
    }

    private static int count(ServerPlayer player, ItemStack like) {
        return player.getInventory().items.stream().mapToInt(stack -> stack.is(like.getItem()) ? stack.getCount() : 0).sum();
    }

    private static void assertLoose(GameTestHelper helper, ServerPlayer player, ItemStack source) {
        ItemStack found = player.getInventory().items.stream().filter(stack -> stack.is(source.getItem())).findFirst()
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(found != source && AmmoToolItem.currentAmmo(found) == 1, "one loose shot, got " + found);
        helper.assertTrue(!found.has(ForgeweaveDataComponents.TOOL_LEVEL.get()) && !found.has(ForgeweaveDataComponents.TOOL_ID.get()),
                "it must have no level and no id, got " + found.getComponentsPatch());
        helper.assertTrue(ForgeweaveModifiers.of(found).equals(ForgeweaveModifiers.of(source).subList(0, 3))
                        && ForgeweaveModifiers.freeSlots(found) == 0,
                "it must keep the three modifiers it has slots for, got " + ForgeweaveModifiers.of(found));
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
