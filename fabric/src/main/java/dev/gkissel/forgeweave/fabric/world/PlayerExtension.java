package dev.gkissel.forgeweave.fabric.world;

import net.fabricmc.fabric.api.entity.FakePlayer;

/** Added to {@code Player}. */
public interface PlayerExtension {
    default boolean isFakePlayer() {
        return this instanceof FakePlayer;
    }
}
