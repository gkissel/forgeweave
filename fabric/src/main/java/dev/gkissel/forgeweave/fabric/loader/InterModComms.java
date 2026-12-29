package dev.gkissel.forgeweave.fabric.loader;

import java.util.function.Supplier;

/** Fabric has no messages between mods, so these go nowhere. */
public final class InterModComms {
    public static boolean sendTo(String modId, String method, Supplier<?> thing) {
        return false;
    }

    private InterModComms() {}
}
