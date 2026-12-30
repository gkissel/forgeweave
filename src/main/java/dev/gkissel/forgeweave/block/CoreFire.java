package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.particle.ForgeweaveParticles;

/**
 * What comes out of a smeltery while it heats (issue #1702): embers in the color of its fire from the
 * core's mouth, and fewer of them with a wisp of smoke from its drains.
 *
 * <p>Only {@code animateTick} calls this, so there is nothing to tick: the game asks blocks near the player, more
 * often the nearer they are, and none past 32 blocks. The game's own particle setting applies to all of it.
 */
final class CoreFire {
    private CoreFire() {}

    static void fromCore(Level level, BlockPos pos, BlockState core, RandomSource random) {
        Direction out = core.getValue(SmelteryControllerBlock.FACING);
        if (!shows(level, pos, out)) {
            return;
        }
        // The Deep Core's mouth is a crack: narrow, and most of the block high.
        boolean crack = tier(core) == SmelteryCore.DEEP;
        double wide = crack ? 0.2 : 0.5;
        double low = crack ? 0.3 : 0.58;
        double high = crack ? 0.8 : 0.75;
        if (random.nextBoolean()) {
            spawn(level, ember(core), pos, out, (random.nextDouble() - 0.5) * wide, low + random.nextDouble() * (high - low), random);
        }
    }

    /** @param core the state of the core that owns the drain */
    static void fromDrain(Level level, BlockPos pos, Direction out, BlockState core, RandomSource random) {
        if (!core.hasProperty(SmelteryControllerBlock.HEATING) || !core.getValue(SmelteryControllerBlock.HEATING) || !shows(level, pos, out)) {
            return;
        }
        if (random.nextBoolean()) {
            return;
        }
        double side = (random.nextDouble() - 0.5) * 0.25;
        double up = 0.45 + random.nextDouble() * 0.2;
        spawn(level, random.nextInt(4) == 0 ? ParticleTypes.SMOKE : ember(core), pos, out, side, up, random);
    }

    private static boolean shows(Level level, BlockPos pos, Direction out) {
        BlockPos front = pos.relative(out);
        return ForgeweaveClientConfig.BRICK_ANIMATION.get() && !level.getBlockState(front).isSolidRender(level, front);
    }

    private static SmelteryCore tier(BlockState core) {
        return ((SmelteryControllerBlock) core.getBlock()).core();
    }

    private static ParticleOptions ember(BlockState core) {
        return switch (tier(core)) {
            case STANDARD -> ForgeweaveParticles.EMBER.get();
            case NETHER -> (SmelteryControllerBlock.burnsBlue(core) ? ForgeweaveParticles.SOUL_EMBER : ForgeweaveParticles.EMBER).get();
            case END -> ForgeweaveParticles.END_EMBER.get();
            case DEEP -> ForgeweaveParticles.SCULK_EMBER.get();
        };
    }

    /** One particle just in front of a block, {@code side} across it and {@code up} from its foot, drifting out of it. */
    private static void spawn(Level level, ParticleOptions particle, BlockPos pos, Direction out, double side, double up, RandomSource random) {
        double push = 0.006 + random.nextDouble() * 0.014;
        level.addParticle(particle, pos.getX() + 0.5 + SmelteryControllerBlock.offsetAlong(out, 0.53, side), pos.getY() + up,
                pos.getZ() + 0.5 + SmelteryControllerBlock.offsetAcross(out, 0.53, side), out.getStepX() * push, 0, out.getStepZ() * push);
    }
}
