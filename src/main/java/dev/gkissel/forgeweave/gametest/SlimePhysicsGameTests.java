package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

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
    /** Congealed slime's collision box is 10 pixels tall. */
    private static final double CONGEALED_HEIGHT = 0.625;
    private static final double EPSILON = 1.0E-6;

    @GameTest(template = "empty")
    public static void congealedSlimeThrowsAFastLandingBackUpAtOnePointTwoTimesItsSpeed(GameTestHelper helper) {
        helper.setBlock(FLOOR, ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get());
        // Touching down at the start, the middle and the end of the tick's fall must not change the rebound.
        for (double drop : new double[] {0.01, 0.25, 0.49}) {
            Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, above(CONGEALED_HEIGHT + drop));
            land(pig, 0.5);
            assertClose(helper, 0.6, pig.getDeltaMovement().y, "a -0.5 landing must rebound at 0.6 after falling " + drop);
            helper.assertTrue(pig.fallDistance == 0.0, "the bounce must reset fall distance");
            pig.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void congealedSlimeThrowsADroppedItemBackUpToo(GameTestHelper helper) {
        helper.setBlock(FLOOR, ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get());
        Vec3 pos = helper.absoluteVec(above(CONGEALED_HEIGHT + 0.25));
        ItemEntity item = new ItemEntity(helper.getLevel(), pos.x, pos.y, pos.z, new ItemStack(Items.STICK));
        helper.getLevel().addFreshEntity(item);
        land(item, 0.5);
        assertClose(helper, 0.6, item.getDeltaMovement().y, "an item landing at -0.5 must rebound at 0.6");
        helper.assertFalse(item.onGround(), "a bouncing item must be off the ground");
        item.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void congealedSlimeLetsASlowLandingStop(GameTestHelper helper) {
        helper.setBlock(FLOOR, ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get());
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, above(CONGEALED_HEIGHT + 0.1));
        land(pig, 0.2);
        assertClose(helper, 0.0, pig.getDeltaMovement().y, "a landing slower than 0.25 must stop like on any block");
        helper.succeed();
    }

    /** Since 26.2 a slime block only bounces if its properties say so; the coloured ones must match vanilla's. */
    @GameTest(template = "empty")
    public static void colouredSlimeBlocksBounceLikeVanillas(GameTestHelper helper) {
        double vanilla = slimeRebound(helper, Blocks.SLIME_BLOCK);
        helper.assertTrue(vanilla > 0.4, "vanilla's slime block bounces, got " + vanilla);
        for (ForgeweaveBlocks.SlimeFamily family : ForgeweaveBlocks.slimeFamilies()) {
            if (family.slimeBlock() != null) {
                assertClose(helper, vanilla, slimeRebound(helper, family.slimeBlock().get()),
                        family.colour() + " slime block must bounce like vanilla's");
            }
        }
        helper.succeed();
    }

    private static double slimeRebound(GameTestHelper helper, Block block) {
        helper.setBlock(FLOOR, block);
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, above(1.25));
        land(pig, 0.5);
        double rebound = pig.getDeltaMovement().y;
        pig.discard();
        return rebound;
    }

    /** One tick's move at {@code speed} straight down, which is how the game runs a landing. */
    private static void land(Entity entity, double speed) {
        entity.setDeltaMovement(0.0, -speed, 0.0);
        entity.setOldPosAndRot();
        Vec3 from = entity.position();
        entity.move(MoverType.SELF, entity.getDeltaMovement());
        // Where a tick checks for the fall since 26.4. Up to 26.3 move() did it itself.
        entity.applyEffectsFromBlocks(from, entity.position());
    }

    private static Vec3 above(double height) {
        return new Vec3(FLOOR.getX() + 0.5, FLOOR.getY() + height, FLOOR.getZ() + 0.5);
    }

    @GameTest(template = "empty")
    public static void fallingOntoCongealedSlimeDoesNoDamage(GameTestHelper helper) {
        helper.setBlock(FLOOR, ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get());
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, FLOOR.above());
        float before = pig.getHealth();

        ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get().fallOn(helper.getLevel(),
                helper.getBlockState(FLOOR), helper.absolutePos(FLOOR), pig, 20.0);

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
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, FLOOR.above());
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
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, above(height));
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
