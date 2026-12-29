package dev.gkissel.forgeweave.fabric.gametest.support;

import java.util.List;

/** What NeoForge knows of mods that failed to load. Fabric stops the game instead. */
public final class ModLoader {
    public static List<String> getLoadingIssues() {
        return List.of();
    }

    private ModLoader() {}
}
