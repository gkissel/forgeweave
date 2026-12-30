package dev.gkissel.forgeweave.entity;

import java.util.Optional;

import org.joml.Vector3f;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where a thrown weapon struck a mob, seen from the mob: its feet are at 0 and its body looks along +z, so the
 * place stays on it while it walks and turns.
 *
 * @param at the place on the edge of its hitbox
 * @param along the way the weapon was flying, 1 long
 */
public record HitPlace(Vector3f at, Vector3f along) {

    /** How far vanilla looks around a mob when an arrow flies past. */
    private static final double REACH = 0.3;

    /** Before {@code projectile} has moved or slowed down: vanilla does not say where on the mob a hit was. */
    public static HitPlace of(Projectile projectile, LivingEntity target) {
        Vec3 from = projectile.position();
        Vec3 motion = projectile.getDeltaMovement();
        AABB box = target.getBoundingBox();
        Optional<Vec3> struck = box.contains(from) ? Optional.empty()
                : box.clip(from, from.add(motion)).or(() -> box.inflate(REACH).clip(from, from.add(motion)));
        Vec3 near = struck.orElse(from);
        Vec3 place = new Vec3(Mth.clamp(near.x, box.minX, box.maxX), Mth.clamp(near.y, box.minY, box.maxY),
                Mth.clamp(near.z, box.minZ, box.maxZ));
        Vec3 way = motion.lengthSqr() > 1.0E-7 ? motion.normalize() : target.position().subtract(from).normalize();
        float turn = target.yBodyRot * Mth.DEG_TO_RAD;
        return new HitPlace(place.subtract(target.position()).yRot(turn).toVector3f(), way.yRot(turn).toVector3f());
    }

    /** The place in the world, now that {@code target} stands where it stands. */
    public Vec3 on(LivingEntity target) {
        return new Vec3(at).yRot(-target.yBodyRot * Mth.DEG_TO_RAD).add(target.position());
    }

    /** The way it was flying, now that {@code target} faces where it faces. */
    public Vec3 facing(LivingEntity target) {
        return new Vec3(along).yRot(-target.yBodyRot * Mth.DEG_TO_RAD);
    }
}
