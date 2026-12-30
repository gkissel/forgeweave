package dev.gkissel.forgeweave.fabric.world;

import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.world.entity.item.ItemEntity;

/** Added to {@code ItemEntity}. */
public interface ItemEntityExtension {
    /** The one player who may pick the item up, or null when anyone may. */
    @Nullable
    default UUID getTarget() {
        return ((ItemEntity) this).target;
    }
}
