package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.item.ItemEntity;

/** A dropped item has lain around for its whole life. Without extra life it is gone. */
public final class ItemExpireEvent extends EntityEvent {
    private int extraLife;

    public ItemExpireEvent(ItemEntity entity) {
        super(entity);
    }

    @Override
    public ItemEntity getEntity() {
        return (ItemEntity) super.getEntity();
    }

    /** Ticks. */
    public int getExtraLife() {
        return extraLife;
    }

    public void setExtraLife(int extraLife) {
        this.extraLife = extraLife;
    }

    public void addExtraLife(int extraLife) {
        this.extraLife += extraLife;
    }
}
