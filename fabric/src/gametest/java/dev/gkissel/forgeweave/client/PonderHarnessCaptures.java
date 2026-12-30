package dev.gkissel.forgeweave.client;

import java.util.List;

import net.minecraft.client.Minecraft;

/** Stands in for the root project's class. The Fabric build has no Ponder scenes. */
final class PonderHarnessCaptures {
    record Capture(String fileName) {}

    static final List<Capture> CAPTURES = List.of();

    static void open(Capture capture) {}

    static boolean finished(Minecraft minecraft) {
        return true;
    }

    static int visibleBlockCount(Minecraft minecraft) {
        return 0;
    }

    private PonderHarnessCaptures() {}
}
