package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;

/**
 * 1.12's slime block physics: congealed slime's landing bounce ({@code BlockSlimeCongealed}), the
 * jump boosts from {@code BlockEvents#onLivingJump}, and slimy mud's slowdown
 * ({@code BlockSoil#processSlimyMud}).
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SlimePhysicsGameTests {

    private static final BlockPos FLOOR = new BlockPos(1, 1, 1);
    private static final double EPSILON = 1.0E-6;

    @GameTest(template = "empty")
    public static void congealedSlimeThrowsAFastLandingBackUpAtOnePointTwoTimesItsSpeed(GameTestHelper helper) {
        Block congealed = ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get();
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, FLOOR.above());
        pig.setDeltaMovement(0.0, -0.5, 0.0);
        pig.fallDistance = 5.0F;

        congealed.updateEntityAfterFallOn(helper.getLevel(), pig);

        assertClose(helper, 0.6, pig.getDeltaMovement().y, "a -0.5 landing must rebound at 0.6");
        helper.assertTrue(pig.fallDistance == 0.0F, "the bounce must reset fall distance");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void congealedSlimeLetsASlowLandingStop(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, FLOOR.above());
        pig.setDeltaMovement(0.0, -0.2, 0.0);

        ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get().updateEntityAfterFallOn(helper.getLevel(), pig);

        assertClose(helper, 0.0, pig.getDeltaMovement().y, "a landing slower than 0.25 must stop like on any block");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fallingOntoCongealedSlimeDoesNoDamage(GameTestHelper helper) {
        helper.setBlock(FLOOR, ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get());
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, FLOOR.above());
        float before = pig.getHealth();

        ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get().fallOn(helper.getLevel(),
                helper.getBlockState(FLOOR), helper.absolutePos(FLOOR), pig, 20.0F);

        helper.assertTrue(pig.getHealth() == before, "a 20-block fall onto congealed slime must not hurt");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void jumpingOffSlimeBlocksAddsUpstreamsBoost(GameTestHelper helper) {
        double plain = jumpSpeed(helper, Blocks.STONE, 1.0);
        assertClose(helper, plain + 0.25, jumpSpeed(helper, ForgeweaveBlocks.BLUE_CONGEALED_SLIME.get(), 0.625),
                "congealed slime must add 0.25 to a jump");
        assertClose(helper, plain + 0.15, jumpSpeed(helper, ForgeweaveBlocks.SLIMY_MUD_GREEN.get(), 1.0),
                "green slimy mud must add 0.15 to a jump");
        assertClose(helper, plain + 0.15, jumpSpeed(helper, ForgeweaveBlocks.SLIMY_MUD_BLUE.get(), 1.0),
                "blue slimy mud must add 0.15 to a jump");
        assertClose(helper, plain + 0.06, jumpSpeed(helper, ForgeweaveBlocks.PURPLE_SLIME_SOIL.dirt().get(), 1.0),
                "slime dirt must add 0.06 to a jump");
        assertClose(helper, plain + 0.06, jumpSpeed(helper, ForgeweaveBlocks.GREEN_SLIME_SOIL.grass().get(), 1.0),
                "slime grass must add 0.06 to a jump");
        assertClose(helper, plain, jumpSpeed(helper, ForgeweaveBlocks.SLIMY_MUD_MAGMA.get(), 1.0),
                "magma slimy mud has no jump boost upstream");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void slimyMudSlowsWalkersToFourTenthsAndWeakensThem(GameTestHelper helper) {
        helper.setBlock(FLOOR, ForgeweaveBlocks.SLIMY_MUD_GREEN.get());
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, FLOOR.above());
        pig.setDeltaMovement(1.0, 0.0, 0.5);

        ForgeweaveBlocks.SLIMY_MUD_GREEN.get().stepOn(helper.getLevel(), helper.absolutePos(FLOOR),
                helper.getBlockState(FLOOR), pig);

        Vec3 movement = pig.getDeltaMovement();
        assertClose(helper, 0.4, movement.x, "slimy mud must keep 0.4 of x speed");
        assertClose(helper, 0.2, movement.z, "slimy mud must keep 0.4 of z speed");
        helper.assertTrue(pig.hasEffect(MobEffects.WEAKNESS), "slimy mud must apply Weakness");
        helper.succeed();
    }

    /** The upward speed of a pig jumping off a block, standing at {@code height} within the block's space. */
    private static double jumpSpeed(GameTestHelper helper, Block floor, double height) {
        helper.setBlock(FLOOR, floor);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG,
                new Vec3(FLOOR.getX() + 0.5, FLOOR.getY() + height, FLOOR.getZ() + 0.5));
        pig.setDeltaMovement(Vec3.ZERO);
        pig.jumpFromGround();
        double speed = pig.getDeltaMovement().y;
        pig.discard();
        return speed;
    }

    private static void assertClose(GameTestHelper helper, double expected, double actual, String message) {
        helper.assertTrue(Math.abs(expected - actual) < EPSILON, message + ", expected " + expected + " got " + actual);
    }

    private SlimePhysicsGameTests() {}
}
