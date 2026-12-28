package dev.gkissel.forgeweave.fabric.gametest;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.gametest.hook.FluidPhysicsGameTests;

/**
 * How a mob sinks, swims up, walks and drifts in our fluids. Minecraft 26.4 has one way for every fluid that
 * is not water. This version gets that way from {@code FluidMovementMixin}.
 */
public class LivingInFluidGameTests {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    @GameTest
    public void inMoltenIron(GameTestHelper helper) {
        scenes(helper, ForgeweaveFluids.IRON.block().get(), """
                sinks 0.0000 -0.4799 0.0000 speed 0.0000 -0.1040 0.0000 fall 0.1807 on fire air 300
                swims up 0.0000 0.3209 0.0000 speed 0.0000 0.0258 0.0000 fall 0.0000 on fire air 300
                walks 0.0000 -0.2888 0.2006 speed 0.0000 -0.0922 0.0197 fall 0.1434 on fire air 300
                rises 0.1875 1.0498 0.0000 speed 0.0063 0.0900 0.0000 fall 0.0000 on fire air 300
                drifts 0.0233 0.0000 0.0000 speed 0.0045 -0.0250 0.0000 fall 0.0000 on fire air 300""");
    }

    @GameTest
    public void inBlood(GameTestHelper helper) {
        scenes(helper, ForgeweaveFluids.BLOOD.block().get(), """
                sinks 0.0000 -0.4799 0.0000 speed 0.0000 -0.1040 0.0000 fall 0.1807 air 291
                swims up 0.0000 0.3209 0.0000 speed 0.0000 0.0258 0.0000 fall 0.0000 air 293
                walks 0.0000 -0.2888 0.2006 speed 0.0000 -0.0922 0.0197 fall 0.1434 air 293
                rises 0.1875 1.0498 0.0000 speed 0.0063 0.0900 0.0000 fall 0.0000 air 295
                drifts 0.1155 0.0000 0.0000 speed 0.0263 -0.0250 0.0000 fall 0.0000 air 300""");
    }

    private static void scenes(GameTestHelper helper, Block fluid, String expected) {
        BlockState source = fluid.defaultBlockState();
        List<String> got = new ArrayList<>();
        FluidPhysicsGameTests.fill(helper, source, 4);
        got.add("sinks " + FluidPhysicsGameTests.pig(helper, pig -> {}, 8));
        got.add("swims up " + FluidPhysicsGameTests.pig(helper, pig -> {}, pig -> pig.getJumpControl().jump(), 6));
        got.add("walks " + FluidPhysicsGameTests.pig(helper, pig -> {}, pig -> pig.getMoveControl().strafe(1, 0), 6));
        got.add("rises " + FluidPhysicsGameTests.pig(helper, pig -> pig.setDeltaMovement(0.1, 0.4, 0), 4));

        // A flow to the east.
        FluidPhysicsGameTests.fill(helper, Blocks.AIR.defaultBlockState(), 4);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, 2, z)), source.setValue(LiquidBlock.LEVEL, x * 2), FLAGS);
                helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState(), FLAGS);
            }
        }
        got.add("drifts " + FluidPhysicsGameTests.pig(helper, pig -> {}, 4));
        FluidPhysicsGameTests.fill(helper, Blocks.AIR.defaultBlockState(), 4);

        String all = String.join("\n", got);
        helper.assertTrue(all.equals(expected.strip()), "\ngot\n" + all + "\nwant\n" + expected.strip());
        helper.succeed();
    }
}
