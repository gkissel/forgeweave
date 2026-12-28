package dev.gkissel.forgeweave.compat.draconic;

import dev.gkissel.forgeweave.fabric.event.AttackEntityEvent;

/** Stands in for the root project's class while Draconic Evolution has no Fabric build. */
public final class DraconicGuardianCrystals {
    public static void onAttack(AttackEntityEvent event) {}

    private DraconicGuardianCrystals() {}
}
