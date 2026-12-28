package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;

/** A projectile has hit something. If it is canceled the projectile flies on as if it had not. */
public final class ProjectileImpactEvent extends EntityEvent implements ICancellableEvent {
    private final HitResult hit;

    public ProjectileImpactEvent(Projectile projectile, HitResult hit) {
        super(projectile);
        this.hit = hit;
    }

    public Projectile getProjectile() {
        return (Projectile) getEntity();
    }

    public HitResult getRayTraceResult() {
        return hit;
    }
}
