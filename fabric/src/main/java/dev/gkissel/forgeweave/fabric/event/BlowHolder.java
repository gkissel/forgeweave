package dev.gkissel.forgeweave.fabric.event;

import org.jspecify.annotations.Nullable;

/** Put on {@code LivingEntity} by a mixin. */
public interface BlowHolder {
    /** The blow this entity is being dealt right now. */
    @Nullable
    DamageContainer forgeweave$blow();
}
