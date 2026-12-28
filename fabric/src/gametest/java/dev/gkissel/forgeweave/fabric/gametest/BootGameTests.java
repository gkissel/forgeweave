package dev.gkissel.forgeweave.fabric.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTestHelper;

/** Proves the mod loads on a Fabric server at all. */
public final class BootGameTests {
    @GameTest
    public void modIsLoaded(GameTestHelper helper) {
        helper.assertTrue(FabricLoader.getInstance().isModLoaded("forgeweave"), "forgeweave is not loaded");
        helper.succeed();
    }
}
