package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Blocks;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * 1.12's {@code BlockMolten} uses {@code Material.LAVA}, so a molten fluid burns like lava: 4 damage
 * and 15 seconds of fire. Fluids on {@code Material.WATER} (blood, blue and purple slime) never burn.
 * Each test drops a pig into a real source block and lets the server tick it.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class MoltenFluidBurnGameTests {

    private static final BlockPos POOL = new BlockPos(2, 2, 2);
    /** Vanilla lava's 15 seconds, less the ticks the fire may have counted down since the last top-up. */
    private static final int MIN_FIRE_TICKS = 15 * 20 - 20;
    /** Vanilla lava's 4 damage. */
    private static final float LAVA_DAMAGE = 4.0F;
    /** Two seconds in the fluid is ample for a burn to show. */
    private static final int COLD_SOAK_TICKS = 40;

    @GameTest(template = "empty")
    public static void aPigInMoltenIronCatchesFire(GameTestHelper helper) {
        helper.setBlock(POOL, ForgeweaveFluids.IRON.block().get());
        Pig pig = helper.spawn(EntityTypes.PIG, POOL);
        helper.succeedWhen(() -> {
            helper.assertTrue(pig.getRemainingFireTicks() >= MIN_FIRE_TICKS,
                    "molten iron must set the pig alight for 15 seconds, fire ticks " + pig.getRemainingFireTicks());
            helper.assertTrue(pig.getMaxHealth() - pig.getHealth() >= LAVA_DAMAGE,
                    "molten iron must deal lava's 4 damage, took " + (pig.getMaxHealth() - pig.getHealth()));
        });
    }

    /** Temperature does not decide it: molten dirt at 500 is a lava-material fluid upstream too. */
    @GameTest(template = "empty")
    public static void aPigInMoltenDirtCatchesFire(GameTestHelper helper) {
        helper.setBlock(POOL, ForgeweaveFluids.MOLTEN_DIRT.block().get());
        Pig pig = helper.spawn(EntityTypes.PIG, POOL);
        helper.succeedWhen(() -> helper.assertTrue(pig.isOnFire(), "molten dirt must set the pig alight"));
    }

    @GameTest(template = "empty")
    public static void aPigInBloodDoesNotBurn(GameTestHelper helper) {
        assertColdFluidDoesNotBurn(helper, ForgeweaveFluids.BLOOD);
    }

    @GameTest(template = "empty")
    public static void aPigInBlueSlimeDoesNotBurn(GameTestHelper helper) {
        assertColdFluidDoesNotBurn(helper, ForgeweaveFluids.BLUE_SLIME);
    }

    /** Molten slime has no 1.12 block; the maintainer chose to have it burn like the metals. */
    @GameTest(template = "empty")
    public static void aPigInMoltenSlimeCatchesFire(GameTestHelper helper) {
        helper.setBlock(POOL, ForgeweaveFluids.SLIME.block().get());
        Pig pig = helper.spawn(EntityTypes.PIG, POOL);
        helper.succeedWhen(() -> helper.assertTrue(pig.isOnFire(), "molten slime must set the pig alight"));
    }

    private static void assertColdFluidDoesNotBurn(GameTestHelper helper, ForgeweaveFluids.MoltenMetal fluid) {
        // A pig left to itself floats, and now and then hops clear of the surface. Without AI it stays in,
        // and the floor keeps it from sinking out before the fluid has flowed down.
        helper.setBlock(POOL.below(), Blocks.STONE);
        helper.setBlock(POOL, fluid.block().get());
        Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, POOL);
        helper.runAfterDelay(COLD_SOAK_TICKS, () -> {
            helper.assertTrue(pig.isInFluidType(fluid.fluidType().get()), "the pig must actually be in " + fluid.name());
            helper.assertFalse(pig.isOnFire(), fluid.name() + " must not set the pig alight");
            helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), fluid.name() + " must not hurt the pig");
            helper.succeed();
        });
    }

    private MoltenFluidBurnGameTests() {}
}
