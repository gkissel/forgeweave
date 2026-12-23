package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * Upstream 1.12's {@code shared/BlockEvents#onLivingJump} (NOTICE.md): jumping off slime blocks
 * adds to the jump. Congealed slime adds 0.25 blocks a tick of upward speed, green and blue slimy
 * mud 0.15, and slime dirt and slime grass of any colour 0.06, each with a slime squish.
 */
public final class SlimeJumpBoost {
    /** Upstream's {@code bounce(entity, 0.25f)} for {@code blockSlimeCongealed}. */
    static final float CONGEALED_SLIME = 0.25F;
    /** Upstream's {@code bounce(entity, 0.15f)} for {@code SLIMY_MUD_GREEN} and {@code SLIMY_MUD_BLUE}. */
    static final float SLIMY_MUD = 0.15F;
    /** Upstream's {@code bounce(entity, 0.06f)} for {@code slimeDirt} and {@code slimeGrass}. */
    static final float SLIME_SOIL = 0.06F;

    private SlimeJumpBoost() {}

    public static void onLivingJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        Level level = entity.level();
        // Upstream: the block at the entity's feet, or the one under it if that is air. Congealed
        // slime is only 10/16 tall, so an entity on it stands inside its block space.
        BlockPos pos = entity.blockPosition();
        if (level.isEmptyBlock(pos)) {
            pos = pos.below();
        }
        float boost = boostFor(level.getBlockState(pos).getBlock());
        if (boost > 0) {
            entity.setDeltaMovement(entity.getDeltaMovement().add(0.0D, boost, 0.0D));
            entity.playSound(SoundEvents.SLIME_SQUISH, 0.5F + boost, 1.0F);
        }
    }

    static float boostFor(Block block) {
        if (block instanceof CongealedSlimeBlock) {
            return CONGEALED_SLIME;
        }
        if (block instanceof SlimyMudBlock) {
            return SLIMY_MUD;
        }
        if (block instanceof SlimeGrassBlock) {
            return SLIME_SOIL;
        }
        for (ForgeweaveBlocks.SlimeSoil soil : ForgeweaveBlocks.slimeSoils()) {
            if (soil.dirt().get() == block) {
                return SLIME_SOIL;
            }
        }
        return 0.0F;
    }
}
