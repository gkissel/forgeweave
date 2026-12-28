package dev.gkissel.forgeweave.fabric.fluid;

import java.util.Optional;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** A fluid that flows like water, seven blocks far, and never makes new source blocks. */
public abstract class BaseFlowingFluid extends FlowingFluid {
    private final Properties properties;

    protected BaseFlowingFluid(Properties properties) {
        this.properties = properties;
    }

    public FluidType type() {
        return properties.type.get();
    }

    @Override
    public Fluid getSource() {
        return properties.still.get();
    }

    @Override
    public Fluid getFlowing() {
        return properties.flowing.get();
    }

    @Override
    public boolean isSame(Fluid other) {
        return other == getSource() || other == getFlowing();
    }

    @Override
    public Item getBucket() {
        return properties.bucket == null ? Items.AIR : properties.bucket.get();
    }

    @Override
    public Optional<SoundEvent> getPickupSound() {
        return Optional.ofNullable(type().getSound(SoundActions.BUCKET_FILL));
    }

    @Override
    protected boolean canConvertToSource(ServerLevel level) {
        return false;
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
    }

    @Override
    protected int getSlopeFindDistance(LevelReader level) {
        return 4;
    }

    @Override
    protected int getDropOff(LevelReader level) {
        return 1;
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return 5;
    }

    @Override
    protected float getExplosionResistance() {
        return 1.0F;
    }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid other, Direction direction) {
        return direction == Direction.DOWN && !isSame(other);
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        return properties.block == null ? Blocks.AIR.defaultBlockState()
                : properties.block.get().defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
    }

    /** What Fabric tells other mods about this fluid. */
    public FluidVariantAttributeHandler attributes() {
        return new FluidVariantAttributeHandler() {
            @Override
            public Component getName(FluidVariant variant) {
                return type().getDescription();
            }

            @Override
            public Optional<SoundEvent> getEmptySound(FluidVariant variant) {
                return Optional.ofNullable(type().getSound(SoundActions.BUCKET_EMPTY));
            }

            @Override
            public int getLightEmission(FluidVariant variant) {
                return type().getLightLevel();
            }

            @Override
            public int getTemperature(FluidVariant variant) {
                return type().getTemperature();
            }
        };
    }

    /** The full block of it. */
    public static class Source extends BaseFlowingFluid {
        public Source(Properties properties) {
            super(properties);
        }

        @Override
        public int getAmount(FluidState state) {
            return FluidState.AMOUNT_FULL;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    /** What runs out of it. */
    public static class Flowing extends BaseFlowingFluid {
        public Flowing(Properties properties) {
            super(properties);
            registerDefaultState(getStateDefinition().any().setValue(LEVEL, 7));
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }

    /** What the two halves of a fluid share, by supplier since none of it is registered yet. */
    public static class Properties {
        private final Supplier<? extends FluidType> type;
        private final Supplier<? extends Fluid> still;
        private final Supplier<? extends Fluid> flowing;
        @javax.annotation.Nullable
        private Supplier<? extends LiquidBlock> block;
        @javax.annotation.Nullable
        private Supplier<? extends Item> bucket;

        public Properties(Supplier<? extends FluidType> type, Supplier<? extends Fluid> still, Supplier<? extends Fluid> flowing) {
            this.type = type;
            this.still = still;
            this.flowing = flowing;
        }

        public Properties block(Supplier<? extends LiquidBlock> block) {
            this.block = block;
            return this;
        }

        public Properties bucket(Supplier<? extends Item> bucket) {
            this.bucket = bucket;
            return this;
        }
    }
}
