package dev.gkissel.forgeweave.gametest;

import java.util.function.IntPredicate;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.WornModifiers;
import dev.gkissel.forgeweave.movement.DoubleJump;
import dev.gkissel.forgeweave.movement.SlowGlide;

/** Slow Glide (issue #1498), on the harness of {@link DoubleJumpGameTests}: real move packets, one a tick. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SlowGlideGameTests {

    private static final BlockPos STAND = DoubleJumpGameTests.STAND;
    private static final double HEIGHT = 15.5;

    private static ItemStack gliding(GameTestHelper helper, Player player, ItemStack... more) {
        ItemStack piece = DoubleJumpGameTests.chestplate(helper, player, new ItemStack(Items.PHANTOM_MEMBRANE, 4));
        for (ItemStack reagent : more) {
            piece = ArmorModifierGameTests.apply(helper, player, piece, reagent);
        }
        return piece;
    }

    private static ServerPlayer glider(GameTestHelper helper) {
        ServerPlayer player = DoubleJumpGameTests.airborne(helper, HEIGHT);
        player.setItemSlot(EquipmentSlot.CHEST, gliding(helper, player));
        return player;
    }

    /** What a fall did: the health it cost, how long it took and how much of it was glided. */
    private record Fall(float hurt, int ticks, int glided) {}

    /** Falls to the floor, or into {@code water} blocks of water over it, holding the key on the ticks {@code held} names. */
    private static Fall fall(GameTestHelper helper, ServerPlayer player, int water, IntPredicate held) {
        double floor = helper.absoluteVec(Vec3.atBottomCenterOf(STAND)).y;
        float health = player.getHealth();
        double speed = 0.0;
        boolean open = false;
        int glided = 0;
        int tick = 0;
        for (; tick < 400 && player.getY() > floor && !(water > 0 && player.isInWater()); tick++) {
            boolean wants = speed < 0.0 && held.test(tick) && glided < SlowGlide.MAX_TICKS;
            if (wants != open) {
                open = wants;
                helper.assertTrue(SlowGlide.set(player, open), "the server must go along at tick " + tick);
            }
            helper.assertValueEqual(SlowGlide.isGliding(player), open, "the server's own idea of the glide at tick " + tick);
            if (open) {
                speed = Math.max(speed, -SlowGlide.FALL_SPEED);
                glided++;
            }
            double y = Math.max(floor, player.getY() + speed);
            DoubleJumpGameTests.step(player, y, y <= floor);
            speed = (speed - 0.08) * 0.98;
        }
        return new Fall(health - player.getHealth(), tick, glided);
    }

    private static void sameFall(GameTestHelper helper, float hurt, float plain, String what) {
        helper.assertTrue(hurt >= plain && hurt <= plain + 1.0F, what + ": " + hurt + ", the plain fall " + plain);
    }

    // ---------------------------------------------------------------- the glide

    /** 3 blocks per second straight down, with the way forward untouched, and never a push up or a brake on a rise. */
    @GameTest(template = "empty", skyAccess = true)
    public static void theFallIsCappedAtThreeBlocksPerSecond(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(Vec3.atBottomCenterOf(STAND.above(20))));
        player.setDeltaMovement(0.2, -1.5, 0.1);
        double top = player.getY();
        for (int i = 0; i < 20; i++) {
            SlowGlide.slow(player);
            player.tick();
        }
        double fallen = top - player.getY();
        helper.assertTrue(Math.abs(fallen - 3.0) < 0.01, "blocks fallen in 1 second: " + fallen);

        player.setDeltaMovement(0.2, 0.3, 0.1);
        SlowGlide.slow(player);
        helper.assertValueEqual(player.getDeltaMovement(), new Vec3(0.2, 0.3, 0.1), "motion on the way up");
        helper.succeed();
    }

    // ---------------------------------------------------------------- no protection

    /**
     * The whole point of the rule: 3 seconds of gliding land as hard as none, wherever they are spent. Vanilla
     * leaves the last tick of any fall out, and a slower one leaves out less, so a glide may cost the half
     * heart that rounding saved the plain fall. It never costs less.
     */
    @GameTest(template = "empty", skyAccess = true, timeoutTicks = 200)
    public static void aGlideDoesNotReduceFallDamage(GameTestHelper helper) {
        Fall plain = fall(helper, glider(helper), 0, tick -> false);
        helper.assertTrue(plain.hurt() >= 12.0F, "a plain fall of 15.5 blocks costs " + plain.hurt());

        Fall early = fall(helper, glider(helper), 0, tick -> true);
        helper.assertValueEqual(early.glided(), SlowGlide.MAX_TICKS, "ticks glided from the start");
        helper.assertTrue(early.ticks() > plain.ticks() + 30, "and it did slow the fall: " + early.ticks() + " ticks");
        sameFall(helper, early.hurt(), plain.hurt(), "damage after 3 seconds of gliding");

        Fall landing = fall(helper, glider(helper), 0, tick -> tick >= plain.ticks() - 6);
        helper.assertTrue(landing.glided() > 0 && landing.glided() < SlowGlide.MAX_TICKS,
                "still gliding as it lands, " + landing.glided() + " ticks");
        sameFall(helper, landing.hurt(), plain.hurt(), "damage landing in the middle of a glide");

        Fall flicker = fall(helper, glider(helper), 0, tick -> tick % 2 == 0);
        helper.assertTrue(flicker.glided() > 10, "the key went up and down over " + flicker.glided() + " glided ticks");
        sameFall(helper, flicker.hurt(), plain.hurt(), "damage with the key pressed again and again");
        helper.succeed();
    }

    /** Water saves a glider the way it saves anybody, and the fall is over in neither case before it is reached. */
    @GameTest(template = "empty", skyAccess = true, timeoutTicks = 200)
    public static void glidingIntoWaterIsVanillasLanding(GameTestHelper helper) {
        for (boolean glide : new boolean[] {false, true}) {
            ServerPlayer player = glider(helper);
            for (int x = 5; x <= 9; x++) {
                for (int z = 2; z <= 6; z++) {
                    for (int y = 1; y <= 3; y++) {
                        helper.setBlock(new BlockPos(x, y, z), x == 5 || x == 9 || z == 2 || z == 6 ? Blocks.STONE : Blocks.WATER);
                    }
                }
            }
            float[] fallen = {0.0F};
            Fall fall = fall(helper, player, 3, tick -> {
                fallen[0] = Math.max(fallen[0], player.fallDistance);
                return glide;
            });
            helper.assertTrue(fallen[0] > 10.0F, "the fall counted down to the water: " + fallen[0] + ", gliding " + glide);
            helper.assertValueEqual(fall.hurt(), 0.0F, "damage in deep water, gliding " + glide);
            helper.assertFalse(SlowGlide.isGliding(player), "water ends the glide");
        }
        helper.succeed();
    }

    /** A server without flight kicks after 4 seconds in open air. A jump, 3 seconds of glide and a fall take longer. */
    @GameTest(template = "empty", skyAccess = true, timeoutTicks = 200)
    public static void aLongGlideIsNotTakenForFlying(GameTestHelper helper) {
        helper.assertFalse(helper.getLevel().getServer().isFlightAllowed(), "this server must be one that kicks");
        ServerPlayer player = DoubleJumpGameTests.airborne(helper, 40.0);
        player.setItemSlot(EquipmentSlot.CHEST, gliding(helper, player, new ItemStack(Items.WIND_CHARGE, 8)));
        helper.assertTrue(DoubleJump.accept(player), "the jump");
        DoubleJumpGameTests.step(player, player.getY() + DoubleJump.SPEED, false);
        Fall fall = fall(helper, player, 0, tick -> tick >= 20);
        helper.assertTrue(fall.ticks() > 100 && fall.glided() == SlowGlide.MAX_TICKS, "ticks in the air: " + fall);
        helper.assertFalse(player.hasDisconnected(), "the server must not kick");
        helper.succeed();
    }

    // ---------------------------------------------------------------- who may, and for how long

    @GameTest(template = "empty", skyAccess = true)
    public static void theServerRefusesAGlideThePlayerHasNoRightTo(GameTestHelper helper) {
        ServerPlayer player = DoubleJumpGameTests.airborne(helper, 6.0);
        ItemStack gliding = gliding(helper, player);
        helper.assertFalse(SlowGlide.set(player, true), "nothing worn");
        player.setItemSlot(EquipmentSlot.CHEST, DoubleJumpGameTests.chestplate(helper, player, new ItemStack(Items.PHANTOM_MEMBRANE, 3)));
        helper.assertFalse(SlowGlide.set(player, true), "3 of the 4 membranes");
        ItemStack broken = gliding.copy();
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        player.setItemSlot(EquipmentSlot.CHEST, broken);
        helper.assertFalse(SlowGlide.set(player, true), "a Broken chestplate");
        player.setItemSlot(EquipmentSlot.CHEST, gliding);
        BlockPos under = player.blockPosition().below();
        helper.getLevel().setBlockAndUpdate(under, Blocks.STONE.defaultBlockState());
        player.setOnGround(true);
        helper.assertFalse(SlowGlide.set(player, true), "standing on the ground");
        helper.getLevel().setBlockAndUpdate(under, Blocks.AIR.defaultBlockState());
        player.setOnGround(false);
        player.getAbilities().mayfly = true;
        helper.assertFalse(SlowGlide.set(player, true), "a player who can fly");
        player.getAbilities().mayfly = false;
        player.startFallFlying();
        helper.assertFalse(SlowGlide.set(player, true), "gliding on an elytra");
        player.stopFallFlying();
        BlockPos feet = player.blockPosition();
        DoubleJumpGameTests.slime(helper, feet, true);
        helper.assertFalse(SlowGlide.set(player, true), "swimming in a slime channel");
        DoubleJumpGameTests.slime(helper, feet, false);
        helper.assertFalse(SlowGlide.isGliding(player), "none of those opened it");

        helper.assertTrue(SlowGlide.set(player, true), "in the air with the chestplate on");
        player.connection.tick();
        helper.assertTrue(SlowGlide.isGliding(player), "gliding");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.connection.tick();
        helper.assertFalse(SlowGlide.isGliding(player), "taking the chestplate off ends it");
        helper.succeed();
    }

    /** The server's clock runs over however often the glide is opened, and only a landing sets it back. */
    @GameTest(template = "empty", skyAccess = true, timeoutTicks = 200)
    public static void theTimeIsPerFlightAndComesBackOnLanding(GameTestHelper helper) {
        ServerPlayer player = glider(helper);
        int granted = 0;
        for (int i = 0; i < 300; i++) {
            SlowGlide.set(player, i % 7 != 0);
            granted += SlowGlide.isGliding(player) ? 1 : 0;
            player.connection.tick();
        }
        helper.assertTrue(granted >= SlowGlide.MAX_TICKS && granted <= SlowGlide.MAX_TICKS + 20,
                "ticks the server granted out of 300: " + granted);
        helper.assertFalse(SlowGlide.set(player, true), "nothing is left");

        DoubleJumpGameTests.land(helper, player);
        helper.assertTrue(SlowGlide.set(player, true), "the ground gives it back");
        helper.succeed();
    }

    // ---------------------------------------------------------------- beside the others

    /** Both on one chestplate work in one flight, and Elytra Flight takes the place of both. */
    @GameTest(template = "empty", skyAccess = true)
    public static void itSharesAChestplateWithDoubleJumpUntilElytraFlight(GameTestHelper helper) {
        ServerPlayer player = DoubleJumpGameTests.airborne(helper, 8.0);
        ItemStack both = gliding(helper, player, new ItemStack(Items.WIND_CHARGE, 8));
        player.setItemSlot(EquipmentSlot.CHEST, both);
        helper.assertTrue(DoubleJump.accept(player) && SlowGlide.set(player, true), "the jump, then the glide");

        int free = ForgeweaveModifiers.freeSlots(both);
        ItemStack wings = ArmorModifierGameTests.apply(helper, player, both, new ItemStack(Items.ELYTRA));
        helper.assertTrue(ForgeweaveModifiers.entry(wings, WornModifiers.DOUBLE_JUMP_ID) == null
                && ForgeweaveModifiers.entry(wings, WornModifiers.SLOW_GLIDE_ID) == null, "both are gone");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(wings), free + 1, "free slots: 2 back, 1 spent");
        ArmorModifierGameTests.assertRefused(helper,
                ArmorModifierGameTests.load(helper, player, wings, new ItemStack(Items.PHANTOM_MEMBRANE, 4)),
                "a piece with Elytra Flight refuses Slow Glide");
        helper.assertValueEqual(ForgeweaveModifiers.of(wings).size(), 1,
                "modifiers left");
        helper.succeed();
    }
}
