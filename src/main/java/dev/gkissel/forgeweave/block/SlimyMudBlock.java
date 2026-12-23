package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Green and blue slimy mud: upstream 1.12's {@code BlockSoil#processSlimyMud} (NOTICE.md), run from
 * {@code onEntityWalk} for {@code SLIMY_MUD_GREEN} and {@code SLIMY_MUD_BLUE} only. Anything walking
 * on it keeps 0.4 of its horizontal speed each tick, and a living entity gets Weakness for one
 * tick. Magma mud has neither upstream and stays a plain block.
 */
public class SlimyMudBlock extends Block {
    /** Upstream's {@code motionX *= 0.4} and {@code motionZ *= 0.4}. */
    private static final double SPEED_FACTOR = 0.4D;
    /** Upstream's {@code new PotionEffect(MobEffects.WEAKNESS, 1)}: one tick. */
    private static final int WEAKNESS_TICKS = 1;

    public SlimyMudBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(SPEED_FACTOR, 1.0D, SPEED_FACTOR));
        if (!level.isClientSide() && entity instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAKNESS_TICKS));
        }
        super.stepOn(level, pos, state, entity);
    }
}
