package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.movement.WaterWalking;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * Water Walking (issue #1498) on a player moved by vanilla's own tick, with {@link WaterWalking} around it
 * the way {@code client.WaterSteps} runs it. Each test is one server tick, so no water has time to flow.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class WaterWalkingGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    /** The pool: water in x 5 to 9 and z 2 to 8, two deep over a stone floor, its top block at y 2. */
    private static final BlockPos START = new BlockPos(7, 2, 2);
    private static final double SOURCE = 8.0 / 9.0;

    private static ItemStack boots(GameTestHelper helper, Player player, ItemStack... reagents) {
        ItemStack piece = ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(ToolConstants.BOOTS), List.of("iron", "iron"));
        for (ItemStack reagent : reagents) {
            piece = ArmorModifierGameTests.apply(helper, player, piece, reagent);
        }
        return piece;
    }

    private static ItemStack lilies() {
        return new ItemStack(Items.LILY_PAD, 8);
    }

    private static void pool(GameTestHelper helper, Block fluid) {
        for (int x = 4; x <= 10; x++) {
            for (int z = 1; z <= 9; z++) {
                boolean edge = x == 4 || x == 10 || z == 1 || z == 9;
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= 5; y++) {
                    helper.setBlock(new BlockPos(x, y, z), y > 2 ? Blocks.AIR : edge ? Blocks.STONE : fluid);
                }
            }
        }
    }

    private static Player walker(GameTestHelper helper, ItemStack... reagents) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.FEET, boots(helper, player, reagents));
        return player;
    }

    private static double y(GameTestHelper helper, double relative) {
        return helper.absoluteVec(new Vec3(0.0, relative, 0.0)).y;
    }

    /** Stands {@code player} still over {@link #START}, {@code above} blocks over the bottom of the top water block. */
    private static void place(GameTestHelper helper, Player player, double above) {
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(START));
        player.moveTo(at.x, at.y + above, at.z, 0.0F, 0.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(false);
        player.resetFallDistance();
    }

    /** The tick before, whoever's it was: {@link WaterWalking.Before#of} looks at the player in it. */
    private static WaterWalking.Before last;

    /** One tick, walking south when {@code forward} is 1. Answers whether it ended on the water. */
    private static boolean tick(Player player, float forward) {
        last = WaterWalking.Before.of(player, last);
        player.zza = forward;
        player.tick();
        return WaterWalking.after(player, last);
    }

    private static boolean settle(Player player, int ticks) {
        boolean on = false;
        for (int i = 0; i < ticks; i++) {
            on = tick(player, 0.0F);
        }
        return on;
    }

    private static void near(GameTestHelper helper, double actual, double expected, double slack, String what) {
        helper.assertTrue(Math.abs(actual - expected) <= slack, what + ": expected " + expected + ", got " + actual);
    }

    // ---------------------------------------------------------------- the surface

    /** Comes down on the surface and stays: on the ground, dry, exactly at the water's height. */
    @GameTest(template = "empty")
    public static void theSurfaceHoldsAPlayer(GameTestHelper helper) {
        pool(helper, Blocks.WATER);
        Player player = walker(helper, lilies());
        place(helper, player, 2.0);
        helper.assertTrue(settle(player, 40), "on the water after 2 seconds");
        near(helper, player.getY(), y(helper, 2.0 + SOURCE), 1.0E-6, "the feet");
        helper.assertTrue(player.onGround(), "it counts as ground");
        player.tick();
        helper.assertFalse(player.isInWater(), "and the player stays dry");

        for (ItemStack[] without : new ItemStack[][] {{}, {new ItemStack(Items.LILY_PAD, 7)}}) {
            Player plain = walker(helper, without);
            place(helper, plain, 2.0);
            helper.assertFalse(settle(plain, 40), "without the modifier whole, water is water");
            helper.assertTrue(plain.getY() < y(helper, 2.5), "and the player sinks");
        }
        ItemStack broken = player.getItemBySlot(EquipmentSlot.FEET);
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        settle(player, 20);
        helper.assertTrue(player.getY() < y(helper, 2.5), "Broken boots let go");
        helper.succeed();
    }

    private static double pace(Player player) {
        double from = 0.0;
        for (int i = 0; i < 24; i++) {
            from = player.getZ();
            tick(player, 1.0F);
        }
        return (player.getZ() - from) * 20.0;
    }

    /** As fast as on stone, walking and running. */
    @GameTest(template = "empty")
    public static void waterIsWalkedAsFastAsLand(GameTestHelper helper) {
        for (boolean running : new boolean[] {false, true}) {
            double[] pace = new double[2];
            for (int i = 0; i < 2; i++) {
                pool(helper, i == 0 ? Blocks.STONE : Blocks.WATER);
                Player player = walker(helper, lilies());
                place(helper, player, i == 0 ? 1.0 : SOURCE);
                player.setSprinting(running);
                pace[i] = pace(player);
                near(helper, player.getY(), y(helper, i == 0 ? 3.0 : 2.0 + SOURCE), 1.0E-6, "the feet on " + (i == 0 ? "stone" : "water"));
            }
            near(helper, pace[1], pace[0], 0.01, "blocks per second on water, running " + running);
            near(helper, pace[1], running ? 5.6 : 4.3, 0.1, "blocks per second, running " + running);
        }
        helper.succeed();
    }

    /** Down the seven levels of a stream and back up against it, always on its surface. */
    @GameTest(template = "empty")
    public static void flowingWaterCarriesAPlayerUpAndDown(GameTestHelper helper) {
        pool(helper, Blocks.STONE);
        for (int z = 2; z <= 8; z++) {
            for (int x = 5; x <= 9; x++) {
                helper.setBlock(new BlockPos(x, 2, z), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, z - 2));
            }
        }
        Player player = walker(helper, lilies());
        place(helper, player, SOURCE);
        for (int way = 0; way < 2; way++) {
            player.setYRot(way == 0 ? 0.0F : 180.0F);
            for (int i = 0; i < 34; i++) {
                boolean on = tick(player, 0.8F);
                double z = player.getZ() - helper.absoluteVec(Vec3.ZERO).z;
                if (z < 8.6 && z > 2.4) {
                    int highest = (int) Math.floor(z - player.getBbWidth() / 2.0);
                    helper.assertTrue(on, "still on the water at z " + z + ", way " + way);
                    near(helper, player.getY(), y(helper, 2.0 + (8 - Math.max(0, highest - 2)) / 9.0), 1.0E-5, "the feet at z " + z);
                }
            }
        }
        helper.succeed();
    }

    /** A waterlogged slab, whose water is deeper than its stone. */
    @GameTest(template = "empty")
    public static void waterInABlockHoldsAPlayerToo(GameTestHelper helper) {
        pool(helper, Blocks.STONE);
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        for (int x = 5; x <= 9; x++) {
            helper.setBlock(new BlockPos(x, 2, 2), slab);
            helper.setBlock(new BlockPos(x, 2, 3), slab);
        }
        Player player = walker(helper, lilies());
        place(helper, player, 1.5);
        helper.assertTrue(settle(player, 20), "on the water of a waterlogged slab");
        near(helper, player.getY(), y(helper, 2.0 + SOURCE), 1.0E-6, "the feet");
        helper.succeed();
    }

    // ---------------------------------------------------------------- when it is only water

    @GameTest(template = "empty")
    public static void lavaIsNeverWalkedOn(GameTestHelper helper) {
        pool(helper, Blocks.LAVA);
        Player player = walker(helper, lilies());
        place(helper, player, 1.5);
        for (int i = 0; i < 20; i++) {
            helper.assertFalse(tick(player, 0.0F), "lava at tick " + i);
        }
        helper.assertTrue(player.getY() < y(helper, 2.0 + SOURCE), "the player is in it");
        helper.succeed();
    }

    /** Sneaking lets go, and letting go of the key again does not lift a player who is already in the water. */
    @GameTest(template = "empty")
    public static void sneakingSinksAndASwimmerStaysASwimmer(GameTestHelper helper) {
        pool(helper, Blocks.WATER);
        Player player = walker(helper, lilies());
        place(helper, player, SOURCE);
        helper.assertTrue(settle(player, 5), "on the water");
        player.setShiftKeyDown(true);
        helper.assertFalse(settle(player, 20), "sneaking");
        double sunk = player.getY();
        helper.assertTrue(sunk < y(helper, 2.5), "sunk to " + sunk);
        player.setShiftKeyDown(false);
        for (int i = 0; i < 60; i++) {
            player.setJumping(true);
            helper.assertFalse(tick(player, 0.0F), "swimming up must not end on top, tick " + i);
        }
        helper.assertTrue(player.isInWater() && player.getY() > sunk, "swimming at the surface");
        helper.succeed();
    }

    /** Up to 3 blocks the surface holds and hurts nobody. Past that it is vanilla's soft landing. */
    @GameTest(template = "empty")
    public static void aLongFallGoesThrough(GameTestHelper helper) {
        pool(helper, Blocks.WATER);
        Player player = walker(helper, lilies());
        place(helper, player, SOURCE + 2.95);
        helper.assertTrue(settle(player, 40), "2.95 blocks land on it");
        near(helper, player.getHealth(), player.getMaxHealth(), 0.0, "health");
        place(helper, player, SOURCE + 3.1);
        helper.assertFalse(settle(player, 40), "3.1 blocks go through");
        helper.assertTrue(player.isInWater(), "and into the water");
        place(helper, player, SOURCE + 2.0);
        player.fallDistance = 1.5F;
        helper.assertFalse(settle(player, 40), "so does a fall that began higher up");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void flyingAndRidingLeaveWaterAlone(GameTestHelper helper) {
        pool(helper, Blocks.WATER);
        Player player = walker(helper, lilies());
        place(helper, player, SOURCE);
        WaterWalking.Before before = WaterWalking.Before.of(player, null);
        player.getAbilities().flying = true;
        helper.assertFalse(WaterWalking.after(player, before), "flying");
        player.getAbilities().flying = false;
        player.startFallFlying();
        helper.assertFalse(WaterWalking.after(player, before), "on wings");
        player.stopFallFlying();
        var boat = helper.spawn(EntityType.BOAT, START.above());
        player.startRiding(boat, true);
        helper.assertFalse(WaterWalking.after(player, before), "in a boat");
        player.stopRiding();
        boat.discard();
        place(helper, player, SOURCE);
        helper.assertTrue(WaterWalking.after(player, before), "and on foot it holds");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the bank

    /** A bank level with the water's block is a small step. One block higher takes a jump, or High Step. */
    @GameTest(template = "empty")
    public static void theBankIsReachedFromTheWater(GameTestHelper helper) {
        for (int bank = 2; bank <= 3; bank++) {
            for (boolean highStep : new boolean[] {false, true}) {
                pool(helper, Blocks.WATER);
                for (int x = 5; x <= 9; x++) {
                    for (int z = 5; z <= 8; z++) {
                        for (int y = 2; y <= bank; y++) {
                            helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                        }
                    }
                }
                Player player = highStep ? walker(helper, lilies(), new ItemStack(Items.SCAFFOLDING, 8)) : walker(helper, lilies());
                place(helper, player, SOURCE);
                for (int i = 0; i < 24; i++) {
                    tick(player, 0.8F);
                }
                boolean up = player.getY() > y(helper, bank + 0.99);
                helper.assertValueEqual(up, bank == 2 || highStep, "up a bank at height " + bank + " with High Step " + highStep);
                if (!up) {
                    helper.assertTrue(player.onGround(), "still standing on the water in front of it");
                    player.jumpFromGround();
                    for (int i = 0; i < 24; i++) {
                        tick(player, 0.8F);
                    }
                    helper.assertTrue(player.getY() > y(helper, bank + 0.99), "a jump off the water reaches it");
                }
            }
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- the server's half

    @GameTest(template = "empty")
    public static void theServerChecksTheBoots(GameTestHelper helper) {
        pool(helper, Blocks.WATER);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        place(helper, player, SOURCE);
        double on = player.getY();
        helper.assertFalse(WaterWalking.set(player, true), "barefoot");
        helper.assertTrue(player.getY() < on - 0.1, "the server puts the player into the water");
        ItemStack worn = boots(helper, player, lilies());
        ItemStack broken = worn.copy();
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        player.setItemSlot(EquipmentSlot.FEET, broken);
        helper.assertFalse(WaterWalking.set(player, true), "Broken boots");

        place(helper, player, SOURCE);
        player.setItemSlot(EquipmentSlot.FEET, worn);
        helper.assertTrue(WaterWalking.set(player, true) && WaterWalking.isWalking(player), "with the boots on");
        near(helper, player.getY(), on, 1.0E-6, "and stays where it was");
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        player.connection.tick();
        helper.assertFalse(WaterWalking.isWalking(player), "taking them off ends it");
        helper.succeed();
    }
}
