package dev.gkissel.forgeweave.fabric.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Draws {@code forgeweave:masked_fluid}, the model behind our buckets, beside vanilla's lava and water
 * buckets, in the hotbar and in the hand.
 */
public final class BucketModelClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            for (String fluid : new String[] {"lava", "water"}) {
                world.getServer().runCommand("give @a minecraft:stick[minecraft:item_model=\"forgeweave_gametest:" + fluid + "_bucket\"]");
                world.getServer().runCommand("give @a minecraft:" + fluid + "_bucket");
            }
            context.waitTicks(60);
            context.takeScreenshot("buckets");
        }
    }
}
