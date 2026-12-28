package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** An entity is about to be teleported to a place already found safe. A listener can move the place. */
public abstract class EntityTeleportEvent extends EntityEvent implements ICancellableEvent {
    private double targetX;
    private double targetY;
    private double targetZ;

    protected EntityTeleportEvent(Entity entity, double targetX, double targetY, double targetZ) {
        super(entity);
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;
    }

    public double getTargetX() {
        return targetX;
    }

    public void setTargetX(double targetX) {
        this.targetX = targetX;
    }

    public double getTargetY() {
        return targetY;
    }

    public void setTargetY(double targetY) {
        this.targetY = targetY;
    }

    public double getTargetZ() {
        return targetZ;
    }

    public void setTargetZ(double targetZ) {
        this.targetZ = targetZ;
    }

    public Vec3 getTarget() {
        return new Vec3(targetX, targetY, targetZ);
    }

    /** An enderman or a shulker, on its own. */
    public static final class EnderEntity extends EntityTeleportEvent {
        public EnderEntity(LivingEntity entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
        }

        public LivingEntity getEntityLiving() {
            return (LivingEntity) getEntity();
        }
    }

    /** Something eaten, a chorus fruit in vanilla. */
    public static final class ItemConsumption extends EntityTeleportEvent {
        public ItemConsumption(LivingEntity entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
        }

        public LivingEntity getEntityLiving() {
            return (LivingEntity) getEntity();
        }
    }

    /** A player's own ender pearl. */
    public static final class EnderPearl extends EntityTeleportEvent {
        public EnderPearl(Entity entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
        }
    }

    /** {@code /teleport}. */
    public static final class TeleportCommand extends EntityTeleportEvent {
        public TeleportCommand(Entity entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
        }
    }

    /** {@code /spreadplayers}. */
    public static final class SpreadPlayersCommand extends EntityTeleportEvent {
        public SpreadPlayersCommand(Entity entity, double targetX, double targetY, double targetZ) {
            super(entity, targetX, targetY, targetZ);
        }
    }
}
