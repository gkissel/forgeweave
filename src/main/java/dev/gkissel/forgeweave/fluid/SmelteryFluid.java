package dev.gkissel.forgeweave.fluid;

import java.util.function.Supplier;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.pathfinder.PathType;

import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

/**
 * One of {@link ForgeweaveFluids}' fluids. Up to 26.3 the properties here sat on a NeoForge {@code
 * FluidType} next to a still and a flowing fluid. 26.4 has a single fluid that carries them itself.
 */
public final class SmelteryFluid extends BaseFlowingFluid {

    // #285: lava's motion scale, ported 1:1 (TinkerFluids#hot's "from forge lava type" comment; both
    // upstream clones' molten fluids use it -- 1.12's BlockMolten via Material.LAVA, 1.20's hot() via
    // this exact constant).
    private static final double LAVA_FLOW_SCALE = 0.0023333333333333335D;
    private static final double WATER_FLOW_SCALE = 0.014D;

    /** How a fluid behaves in the world. */
    public enum Kind {
        /**
         * Lava-like (#285): it burns and does not drown, mobs path around it, and it has lava's bucket
         * sounds. 1.12's {@code BlockMolten} extends {@code BlockTinkerFluid} with {@code
         * Material.LAVA}; 1.20's {@code TinkerFluids#hot} builds the equivalent property set.
         */
        MOLTEN(LAVA_FLOW_SCALE, 10),
        /**
         * Water-like: 1.12's {@code BlockTinkerFluid} with {@code Material.WATER}, for the bloods,
         * dragon breath and the two slime lakes. It can be swum in, which is the {@code
         * minecraft:swimmable} fluid tag since 26.4, and it does not burn or glow.
         */
        COOL(WATER_FLOW_SCALE, 0);

        private final double flowScale;
        private final int lightLevel;

        Kind(double flowScale, int lightLevel) {
            this.flowScale = flowScale;
            this.lightLevel = lightLevel;
        }

        /** Whether its block sets fire to what stands in it (see {@link MoltenLiquidBlock}). */
        public boolean burns() {
            return this == MOLTEN;
        }

        public int lightLevel() {
            return lightLevel;
        }

        /** The fluid properties both kinds share are the ones a NeoForge fluid had by default up to 26.3. */
        Fluid.Properties properties() {
            Fluid.Properties properties = Fluid.Properties.of()
                    .explosionResistance(1.0F)
                    .fallDistanceMultiplier(0.5F)
                    // Only flying mobs read this. They flew through these fluids as through air.
                    .drag(0.91F)
                    .pathfindable()
                    .lightEmission(lightLevel);
            return burns()
                    ? properties
                            .canDrown(false)
                            .pathType(PathType.LAVA)
                            .adjacentPathType(null)
                            .soundEvent(SoundEvents.BUCKET_FILL_LAVA)
                            .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY_LAVA)
                    : properties;
        }
    }

    private final Kind kind;
    private final int temperature;

    SmelteryFluid(Kind kind, int temperature, Fluid.Properties properties, Supplier<? extends LiquidBlock> block) {
        super(properties, block);
        this.kind = kind;
        this.temperature = temperature;
    }

    public Kind kind() {
        return kind;
    }

    /** In kelvin. {@link FluidTemperatures} is what callers with any fluid ask. */
    public int temperature() {
        return temperature;
    }

    @Override
    public double getFlowScale(Level level) {
        return kind.flowScale;
    }
}
