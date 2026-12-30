package dev.gkissel.forgeweave.fabric.fluid;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;

import dev.gkissel.forgeweave.fabric.transfer.FluidStack;

import javax.annotation.Nullable;

/**
 * What a fluid and its flowing form have in common. Ours are made with {@link Properties}. For everyone else's
 * there is one per fluid, which answers with what Fabric knows about it.
 */
public class FluidType {
    public static final int BUCKET_VOLUME = 1000;

    private static final Map<Fluid, FluidType> OTHERS = new ConcurrentHashMap<>();

    private final Properties properties;
    @Nullable
    private String descriptionId;

    public FluidType(Properties properties) {
        this.properties = properties;
        this.descriptionId = properties.descriptionId;
    }

    public static FluidType of(Fluid fluid) {
        if (fluid instanceof BaseFlowingFluid ours) {
            return ours.type();
        }
        Fluid source = fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
        return OTHERS.computeIfAbsent(source, Other::new);
    }

    /** Tells the type its name, which the registry would do on NeoForge. */
    public void named(ResourceLocation id) {
        if (descriptionId == null) {
            descriptionId = Util.makeDescriptionId("fluid_type", id);
        }
    }

    public String getDescriptionId() {
        return descriptionId;
    }

    public Component getDescription() {
        return Component.translatable(getDescriptionId());
    }

    public Component getDescription(FluidStack stack) {
        return getDescription();
    }

    public int getLightLevel() {
        return properties.lightLevel;
    }

    public int getLightLevel(FluidStack stack) {
        return getLightLevel();
    }

    public int getTemperature() {
        return properties.temperature;
    }

    public int getTemperature(FluidStack stack) {
        return getTemperature();
    }

    public boolean canSwim() {
        return properties.canSwim;
    }

    public boolean canDrown() {
        return properties.canDrown;
    }

    public double motionScale() {
        return properties.motionScale;
    }

    public int getDensity() {
        return properties.density;
    }

    public int getViscosity() {
        return properties.viscosity;
    }

    @Nullable
    public PathType pathType() {
        return properties.pathType;
    }

    @Nullable
    public PathType adjacentPathType() {
        return properties.adjacentPathType;
    }

    @Nullable
    public SoundEvent getSound(SoundAction action) {
        return properties.sounds.get(action);
    }

    /** What a {@link FluidType} is made from. What is not set is as it is for water. */
    public static final class Properties {
        @Nullable
        private String descriptionId;
        private int lightLevel;
        private int temperature = 300;
        private int density = 1000;
        private int viscosity = 1000;
        private boolean canSwim = true;
        private boolean canDrown = true;
        private double motionScale = 0.014D;
        @Nullable
        private PathType pathType = PathType.WATER;
        @Nullable
        private PathType adjacentPathType = PathType.WATER_BORDER;
        private final Map<SoundAction, SoundEvent> sounds = new HashMap<>();

        private Properties() {}

        public static Properties create() {
            return new Properties();
        }

        public Properties descriptionId(String key) {
            descriptionId = key;
            return this;
        }

        public Properties lightLevel(int light) {
            lightLevel = light;
            return this;
        }

        public Properties temperature(int kelvin) {
            temperature = kelvin;
            return this;
        }

        public Properties density(int kilogramsPerCubicMeter) {
            density = kilogramsPerCubicMeter;
            return this;
        }

        public Properties viscosity(int thickness) {
            viscosity = thickness;
            return this;
        }

        public Properties canSwim(boolean can) {
            canSwim = can;
            return this;
        }

        public Properties canDrown(boolean can) {
            canDrown = can;
            return this;
        }

        /** How hard the current pushes. */
        public Properties motionScale(double scale) {
            motionScale = scale;
            return this;
        }

        /** How mobs treat a path through the fluid. */
        public Properties pathType(@Nullable PathType type) {
            pathType = type;
            return this;
        }

        /** How they treat one beside it. */
        public Properties adjacentPathType(@Nullable PathType type) {
            adjacentPathType = type;
            return this;
        }

        public Properties sound(SoundAction action, SoundEvent sound) {
            sounds.put(action, sound);
            return this;
        }
    }

    /** The game's fluids and other mods'. */
    private static final class Other extends FluidType {
        private final Fluid fluid;

        Other(Fluid fluid) {
            super(Properties.create());
            this.fluid = fluid;
        }

        /** Fabric has no answer for the empty fluid. */
        private boolean isNone() {
            return fluid == Fluids.EMPTY;
        }

        @Override
        public Component getDescription() {
            return isNone() ? Component.empty() : FluidVariantAttributes.getName(FluidVariant.of(fluid));
        }

        @Override
        public Component getDescription(FluidStack stack) {
            return isNone() ? Component.empty()
                    : FluidVariantAttributes.getName(FluidVariant.of(fluid, stack.getComponentsPatch()));
        }

        @Override
        public String getDescriptionId() {
            return getDescription().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents named
                    ? named.getKey() : fluid.toString();
        }

        @Override
        public int getLightLevel() {
            return isNone() ? 0 : FluidVariantAttributes.getLuminance(FluidVariant.of(fluid));
        }

        @Override
        public int getTemperature() {
            return isNone() ? 300 : FluidVariantAttributes.getTemperature(FluidVariant.of(fluid));
        }

        @Nullable
        @Override
        public SoundEvent getSound(SoundAction action) {
            if (isNone()) {
                return null;
            }
            return action.equals(SoundActions.BUCKET_FILL) ? FluidVariantAttributes.getFillSound(FluidVariant.of(fluid))
                    : FluidVariantAttributes.getEmptySound(FluidVariant.of(fluid));
        }
    }
}
