package dev.gkissel.forgeweave.fabric.world;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Asks for the attributes of living entities. */
public final class EntityAttributeCreationEvent extends Event {
    public void put(EntityType<? extends LivingEntity> type, AttributeSupplier attributes) {
        FabricDefaultAttributeRegistry.register(type, attributes);
    }
}
