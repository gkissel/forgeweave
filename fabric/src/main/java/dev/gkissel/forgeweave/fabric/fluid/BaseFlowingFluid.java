package dev.gkissel.forgeweave.fabric.fluid;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * A fluid that flows like water, seven blocks far, and never makes new source blocks. It moves what is in it
 * like water too, as NeoForge does with every mod's fluid. The game takes it for lava, and Fabric API asks
 * the {@code canEntity...} questions here instead.
 */
public class BaseFlowingFluid extends FlowingFluid {
    private final FluidTraits traits;
    private final Supplier<? extends LiquidBlock> block;

    protected BaseFlowingFluid(Fluid.Properties properties, Supplier<? extends LiquidBlock> block) {
        super(properties);
        this.traits = FluidTraits.of(properties);
        this.block = block;
    }

    public int lightEmission() {
        return traits.lightEmission;
    }

    public PathType pathType() {
        return traits.pathType;
    }

    @Override
    public boolean canEntityDrownInFluid(LivingEntity entity) {
        return traits.canDrown;
    }

    @Override
    public boolean handleEntityTravelInFluid(LivingEntity entity, Vec3 input, double gravity, boolean falling, double startY) {
        entity.travelInWater(input, gravity, falling, startY);
        return true;
    }

    /** As in water, nobody starts to sprint in a fluid for swimming before their head is under. */
    @Override
    public boolean canEntitySprintInFluid(LivingEntity entity) {
        return !builtInRegistryHolder().is(FluidTags.SWIMMABLE) || entity.isEyeInFluid(FluidTags.SWIMMABLE);
    }

    /** Sneaking dives only where swimming works. */
    @Override
    public boolean canEntityMoveDown(Entity entity) {
        return builtInRegistryHolder().is(FluidTags.SWIMMABLE);
    }

    /** Water's own number. */
    @Override
    public OptionalDouble getItemEntityMovementMultiplier(ItemEntity item) {
        return OptionalDouble.of(0.99F);
    }

    @Override
    protected boolean canConvertToSource(ServerLevel level) {
        return false;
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
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other, Direction direction) {
        return direction == Direction.DOWN && other.getType() != this;
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        LiquidBlock liquid = block.get();
        return liquid == null ? Blocks.AIR.defaultBlockState()
                : liquid.defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
    }

    /** What Fabric tells other mods about this fluid. */
    public FluidVariantAttributeHandler attributes(int temperature) {
        return new FluidVariantAttributeHandler() {
            @Override
            public Component getName(FluidVariant variant) {
                return Component.translatable(traits.descriptionId != null ? traits.descriptionId
                        : Util.makeDescriptionId("fluid", variant.typeHolder().unwrapKey().orElseThrow().identifier()));
            }

            @Override
            public Optional<SoundEvent> getEmptySound(FluidVariant variant) {
                return Optional.ofNullable(traits.sounds.get(SoundActions.BUCKET_EMPTY));
            }

            @Override
            public int getLightEmission(FluidVariant variant) {
                return traits.lightEmission;
            }

            @Override
            public int getTemperature(FluidVariant variant) {
                return temperature;
            }
        };
    }
}
