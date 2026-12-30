package dev.gkissel.forgeweave.fabric.event;

import org.jspecify.annotations.Nullable;

/** Put on {@code LivingEntity} by a mixin. */
public interface TeleportHolder {
    /** Says which event the random teleport that is about to start is about. Null when it is over. */
    void forgeweave$teleport(GameHooks.@Nullable Teleport kind);
}
