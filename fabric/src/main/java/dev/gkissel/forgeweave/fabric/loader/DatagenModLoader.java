package dev.gkissel.forgeweave.fabric.loader;

/** Datagen runs on NeoForge only, so the answer here never changes. */
public final class DatagenModLoader {
    public static boolean isRunningDataGen() {
        return false;
    }

    private DatagenModLoader() {}
}
