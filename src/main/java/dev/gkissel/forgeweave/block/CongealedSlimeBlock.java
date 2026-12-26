package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Congealed slime: upstream 1.12's {@code BlockSlimeCongealed} (NOTICE.md), the block every slime
 * tree's trunk is built from (issue #449, parity audit T18).
 *
 * <p>It looks like a full cube but only collides to ten sixteenths of one -- upstream's
 * {@code AABB = (0, 0, 0) to (1, 0.625, 1)} -- so anything standing on it sinks in to the ankles.
 * Its hardness, its halved friction and its slime footstep sound are block properties, set where
 * it is registered.
 *
 * <p>It also bounces, as upstream's {@code onLanded}/{@code onFallenUpon} do: a mob, player or
 * dropped item landing faster than 0.25 blocks a tick goes back up at 1.2 times its landing speed,
 * and nothing takes fall damage on it. Jumping off it is stronger too, see {@link SlimeJumpBoost}.
 */
public class CongealedSlimeBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 10.0D, 16.0D);
    /** Upstream's {@code entity.motionY < -0.25}: slower landings just stop. */
    private static final double MIN_BOUNCE_SPEED = -0.25D;
    /** Upstream's {@code entity.motionY *= -1.2F}. */
    private static final double BOUNCE_FACTOR = 1.2D;
    /** Vanilla's {@code Entity#getAirDrag}, which is protected. */
    private static final double AIR_DRAG = 0.98D;
    /** What {@code IEntityExtension#getBlockBounciness} multiplies a block's bounce by for anything not living. */
    private static final double NON_LIVING_FACTOR = 0.8D;

    public CongealedSlimeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /**
     * Upstream's {@code onFallenUpon}: {@code entity.fall(fallDistance, 0.0F)}, so no fall damage. A
     * bouncing item also leaves the ground here, or {@code ItemEntity#tick} would hold it still. Since
     * 26.4 this runs after the bounce, so an item on its way up is one that bounced.
     */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        entity.causeFallDamage(fallDistance, 0.0F, level.damageSources().fall());
        if (entity instanceof ItemEntity && entity.getDeltaMovement().y > 0.0D) {
            entity.setOnGround(false);
        }
    }

    /**
     * Upstream's {@code onLanded}. 26.2 and later ask a block for a bounce factor instead of letting it set the
     * entity's motion, and then gives back the gravity and drag of the part of the tick spent falling
     * ({@code Entity#restituteMovementAfterCollisions}). This divides that out again, so the rebound is
     * upstream's 1.2 times the landing speed. The game never asks while the entity is sneaking, so a
     * sneaking player lands without bouncing.
     */
    @Override
    public float getBounceRestitution(Level level, BlockPos pos, BlockState state, Entity entity) {
        double speed = -entity.getDeltaMovement().y;
        boolean living = entity instanceof LivingEntity;
        if (!(living || entity instanceof ItemEntity) || speed <= -MIN_BOUNCE_SPEED) {
            return 0.0F;
        }
        double fallen = Math.clamp((entity.yo - entity.getY()) / speed, 0.0D, 1.0D);
        double vanillaRebound = (speed + fallen * entity.getGravity()) * Mth.lerp(fallen, 1.0D, AIR_DRAG);
        double factor = BOUNCE_FACTOR * speed / vanillaRebound;
        return (float) (living ? factor : factor / NON_LIVING_FACTOR);
    }
}
