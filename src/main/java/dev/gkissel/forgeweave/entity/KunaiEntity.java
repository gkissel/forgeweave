package dev.gkissel.forgeweave.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A thrown kunai (issue #1499). It flies and falls like an arrow, point first. */
public class KunaiEntity extends ThrownAmmoEntity {

    public KunaiEntity(EntityType<? extends KunaiEntity> type, Level level) {
        super(type, level);
    }

    public KunaiEntity(Level level, LivingEntity owner, ItemStack stack) {
        super(ForgeweaveEntities.KUNAI.get(), level, owner, stack);
    }
}
