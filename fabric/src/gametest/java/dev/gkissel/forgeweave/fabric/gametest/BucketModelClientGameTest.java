package dev.gkissel.forgeweave.fabric.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Draws {@code forgeweave:masked_fluid}, the model behind our buckets, with lava in it beside vanilla's
 * lava bucket, and then two of our buckets, a table station and a glass pane.
 */
public final class BucketModelClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runCommand("give @a minecraft:stick[minecraft:item_model=\"forgeweave_gametest:lava_bucket\"]");
            world.getServer().runCommand("give @a minecraft:lava_bucket");
            for (String item : new String[] {"molten_iron_bucket", "blazing_blood_bucket", "crafting_station", "clear_glass_pane"}) {
                world.getServer().runCommand("give @a forgeweave:" + item);
            }
            context.waitTicks(60);
            context.takeScreenshot("buckets");
        }
    }
}
