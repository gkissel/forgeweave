package dev.gkissel.forgeweave.fabric.item;

import net.minecraft.world.entity.item.ItemEntity;

/**
 * How old a dropped item may grow, in ticks. NeoForge keeps the number in a field of the entity, vanilla has a
 * fixed 6000. {@code ItemEntityMixin} holds it, and {@code calls.txt} sends shared code here.
 */
public interface ItemLifespan {
    /** Vanilla's five minutes. */
    int VANILLA = 6000;

    int forgeweave$getLifespan();

    void forgeweave$setLifespan(int ticks);

    static int of(ItemEntity item) {
        return ((ItemLifespan) item).forgeweave$getLifespan();
    }

    static void set(ItemEntity item, int ticks) {
        ((ItemLifespan) item).forgeweave$setLifespan(ticks);
    }
}
