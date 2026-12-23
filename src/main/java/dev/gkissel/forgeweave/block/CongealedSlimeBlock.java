package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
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
    private static final float BOUNCE_FACTOR = 1.2F;
    /** The engine scales every block's restitution by this for anything that is not a living entity. */
    private static final float NON_LIVING_FACTOR = 0.8F;

    public CongealedSlimeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Upstream's {@code onFallenUpon}: {@code entity.fall(fallDistance, 0.0F)}, so no fall damage. */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        entity.causeFallDamage(fallDistance, 0.0F, level.damageSources().fall());
    }

    /**
     * Upstream's {@code onLanded}. 26.3 turned the landing hook into a restitution the engine applies
     * itself, so the bounce is a factor here rather than a new velocity. The engine also takes back the
     * part of this tick's gravity and drag that fell after the landing, and never bounces a sneaking
     * entity.
     */
    @Override
    public float getBounceRestitution(Level level, BlockPos pos, BlockState state, Entity entity) {
        boolean bounces = entity instanceof LivingEntity || entity instanceof ItemEntity;
        if (!bounces || entity.getDeltaMovement().y >= MIN_BOUNCE_SPEED) {
            return 0.0F;
        }
        return entity instanceof ItemEntity ? BOUNCE_FACTOR / NON_LIVING_FACTOR : BOUNCE_FACTOR;
    }

    /** An item left on the ground skips most of its moves ({@link ItemEntity#tick}) and would lose the bounce. */
    @Override
    public void bounceOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        if (entity instanceof ItemEntity) {
            entity.setOnGround(false);
        }
    }
}
