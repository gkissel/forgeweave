package dev.gkissel.forgeweave.fabric.world;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Asks where mobs may appear. */
public final class RegisterSpawnPlacementsEvent extends Event {
    /** What to do about a placement that is there already. Ours are for our own mobs, which have none. */
    public enum Operation {
        REPLACE
    }

    public <T extends Mob> void register(EntityType<T> type, SpawnPlacementType placement, Heightmap.Types heightmap,
            SpawnPlacements.SpawnPredicate<T> allowed, Operation operation) {
        SpawnPlacements.register(type, placement, heightmap, allowed);
    }
}
