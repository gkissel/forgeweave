package dev.gkissel.forgeweave.fabric.fluid;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.transfer.FluidStack;

/**
 * What a still fluid and its flowing half have in common: name, light, heat, sounds and how things move in
 * it. Forgeweave's own say it here. The game's two and those of other mods answer through Fabric's fluid
 * attributes.
 */
public class FluidType {
    /** Millibuckets in a bucket. */
    public static final int BUCKET_VOLUME = 1000;

    static final FluidType WATER = new Foreign(Fluids.WATER);
    static final FluidType LAVA = new Foreign(Fluids.LAVA);
    private static final Map<Fluid, FluidType> FOREIGN = new IdentityHashMap<>();

    private final Properties properties;
    @Nullable
    private String descriptionId;

    public FluidType(Properties properties) {
        this.properties = properties;
    }

    /** The type of any fluid. */
    public static FluidType of(Fluid fluid) {
        if (fluid instanceof BaseFlowingFluid ours) {
            return ours.type();
        }
        if (fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER) {
            return WATER;
        }
        if (fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA) {
            return LAVA;
        }
        synchronized (FOREIGN) {
            return FOREIGN.computeIfAbsent(fluid, Foreign::new);
        }
    }

    /** Called when the type is registered, since its name comes from its id. */
    public void named(Identifier id) {
        descriptionId = Util.makeDescriptionId("fluid_type", id);
    }

    public String getDescriptionId() {
        return descriptionId == null ? "fluid_type.unregistered" : descriptionId;
    }

    public Component getDescription() {
        return Component.translatable(getDescriptionId());
    }

    public int getLightLevel() {
        return properties.lightLevel;
    }

    public int getLightLevel(FluidStack stack) {
        return getLightLevel();
    }

    /** In kelvin. */
    public int getTemperature() {
        return properties.temperature;
    }

    public int getDensity() {
        return properties.density;
    }

    public int getViscosity() {
        return properties.viscosity;
    }

    /** How hard a current pushes. */
    public double motionScale() {
        return properties.motionScale;
    }

    public boolean canSwim() {
        return properties.canSwim;
    }

    public boolean canDrown() {
        return properties.canDrown;
    }

    /** How mobs treat a path through it. */
    public PathType pathType() {
        return properties.pathType;
    }

    /** Where NeoForge lets a fluid move what is in it. Here {@code LivingFluidMovementMixin} does that for all of ours. */
    public boolean move(LivingEntity entity, Vec3 movementVector, double gravity) {
        return false;
    }

    @Nullable
    public SoundEvent getSound(SoundAction action) {
        return properties.sounds.get(action);
    }

    @Nullable
    public SoundEvent getSound(FluidStack stack, SoundAction action) {
        return getSound(action);
    }

    /** What a type is made from. */
    public static final class Properties {
        private int lightLevel;
        private int temperature = 300;
        private int density = 1000;
        private int viscosity = 1000;
        private double motionScale = 0.014D;
        private boolean canSwim = true;
        private boolean canDrown = true;
        private PathType pathType = PathType.WATER;
        private final Map<SoundAction, SoundEvent> sounds = new HashMap<>();

        private Properties() {}

        public static Properties create() {
            return new Properties();
        }

        public Properties lightLevel(int light) {
            this.lightLevel = light;
            return this;
        }

        public Properties temperature(int kelvin) {
            this.temperature = kelvin;
            return this;
        }

        public Properties density(int density) {
            this.density = density;
            return this;
        }

        public Properties viscosity(int viscosity) {
            this.viscosity = viscosity;
            return this;
        }

        public Properties motionScale(double scale) {
            this.motionScale = scale;
            return this;
        }

        public Properties canSwim(boolean canSwim) {
            this.canSwim = canSwim;
            return this;
        }

        public Properties canDrown(boolean canDrown) {
            this.canDrown = canDrown;
            return this;
        }

        public Properties pathType(PathType type) {
            this.pathType = type;
            return this;
        }

        /** Shared code gives none, and the ground beside a fluid goes by {@link #pathType}. */
        public Properties adjacentPathType(@Nullable PathType type) {
            return this;
        }

        public Properties sound(SoundAction action, SoundEvent sound) {
            sounds.put(action, sound);
            return this;
        }
    }

    /** A fluid that is not ours. */
    private static final class Foreign extends FluidType {
        private final Fluid fluid;

        private Foreign(Fluid fluid) {
            super(Properties.create());
            this.fluid = fluid;
        }

        private FluidVariant variant() {
            return FluidVariant.of(fluid);
        }

        @Override
        public Component getDescription() {
            return FluidVariantAttributes.getName(variant());
        }

        @Override
        public int getLightLevel() {
            return FluidVariantAttributes.getLuminance(variant());
        }

        @Override
        public int getTemperature() {
            return FluidVariantAttributes.getTemperature(variant());
        }

        @Nullable
        @Override
        public SoundEvent getSound(SoundAction action) {
            return action.equals(SoundActions.BUCKET_EMPTY) ? FluidVariantAttributes.getEmptySound(variant())
                    : action.equals(SoundActions.BUCKET_FILL) ? FluidVariantAttributes.getFillSound(variant()) : null;
        }
    }
}
