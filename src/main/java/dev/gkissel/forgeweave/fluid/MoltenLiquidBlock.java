package dev.gkissel.forgeweave.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.InsideBlockEffectType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

/**
 * The block of every molten fluid that burns: 1.12's {@code BlockMolten}, which is
 * {@code BlockTinkerFluid} with {@code Material.LAVA}. In 1.12 that material alone is what sets an
 * entity on fire, through vanilla's {@code Entity#setOnFireFromLava}: 4 lava damage and 15 seconds
 * of fire each tick, unless the entity is fire immune. Modern vanilla keys that on the lava fluid
 * tag, which Forgeweave's fluids are not in, so this block applies the same two effects itself, as
 * vanilla's {@code LavaFluid#entityInside} does: 26.1 split the fire out of {@link Entity#lavaHurt}
 * into {@link Entity#lavaIgnite}. The fluid-height check is the 1.20 clone's {@code BurningLiquidBlock} idiom: only an
 * entity actually in the fluid burns, not one merely brushing the block's bounds.
 *
 * <p>Temperature plays no part, as in 1.12: molten gold at 532 burns, blood at 336 and the blue and
 * purple slime fluids do not, because only the lava-material fluids get this block. Molten slime,
 * which 1.12 does not have, gets it by maintainer decision.
 */
public class MoltenLiquidBlock extends LiquidBlock {

    public MoltenLiquidBlock(FlowingFluid fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
            InsideBlockEffectApplier effectApplier, boolean isPrecise) {
        if (entity.getFluidHeight(fluid.getFluidType()) > 0) {
            effectApplier.apply(InsideBlockEffectType.LAVA_IGNITE);
            effectApplier.runAfter(InsideBlockEffectType.LAVA_IGNITE, Entity::lavaHurt);
        }
    }
}
