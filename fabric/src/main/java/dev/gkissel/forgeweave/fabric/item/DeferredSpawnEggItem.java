package dev.gkissel.forgeweave.fabric.item;

import java.util.function.Supplier;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

/** A spawn egg. Entities are registered before items here, so the game's own will do. */
public class DeferredSpawnEggItem extends SpawnEggItem {
    public DeferredSpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int background, int spots, Item.Properties properties) {
        super(type.get(), background, spots, properties);
    }
}
