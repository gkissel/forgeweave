package dev.gkissel.forgeweave.fabric.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.fabric.fluid.FluidMovement;
import dev.gkissel.forgeweave.fabric.fluid.FluidType;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

import java.util.List;

/** Proves the mod loads on a Fabric server at all. */
public final class BootGameTests {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void modIsLoaded(GameTestHelper helper) {
        helper.assertTrue(FabricLoader.getInstance().isModLoaded("forgeweave"), "forgeweave is not loaded");
        helper.succeed();
    }

    /** {@code FluidMovement} goes by two tags, which have to say what each fluid's type says. */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void fluidsMoveAsTheirTypesSay(GameTestHelper helper) {
        for (ForgeweaveFluids.MoltenMetal metal : ForgeweaveFluids.all()) {
            FluidType type = metal.fluidType().get();
            boolean runny = type.canSwim();
            helper.assertTrue(runny == type.canDrown() && type.motionScale() == (runny ? FluidMovement.RUNNY_PUSH : FluidMovement.MOLTEN_PUSH),
                    metal.name() + " is neither of the two kinds");
            for (Fluid fluid : List.of(metal.still().get(), metal.flowing().get())) {
                helper.assertTrue(fluid.is(FluidMovement.RUNNY) == runny && fluid.is(FluidMovement.MOLTEN) == !runny,
                        metal.name() + " is in the wrong tag");
            }
        }
        helper.succeed();
    }
}
