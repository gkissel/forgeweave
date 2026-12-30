package dev.gkissel.forgeweave.fabric.fluid;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluid;

/**
 * How entities move in our fluids. Vanilla measures how deep an entity is in a fluid by tag, and knows water and
 * lava, so our fluids are in two tags of their own, by how hard their current pushes. {@code EntityFluidMixin} has
 * vanilla measure those as well.
 */
public final class FluidMovement {
    /** The molten ones. */
    public static final TagKey<Fluid> MOLTEN = tag("moves_like_lava");
    /** The ones like blood and slime. */
    public static final TagKey<Fluid> RUNNY = tag("moves_like_water");
    public static final double MOLTEN_PUSH = 0.0023333333333333335D;
    public static final double RUNNY_PUSH = 0.014D;

    private static TagKey<Fluid> tag(String path) {
        return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("forgeweave", path));
    }

    /** How deep {@code entity} is in the deeper of our two kinds. */
    public static double depth(Entity entity) {
        return Math.max(entity.getFluidHeight(MOLTEN), entity.getFluidHeight(RUNNY));
    }

    /** Whether {@code entity} is in one of our fluids. All of them carry it the way water does. */
    public static boolean in(Entity entity) {
        return depth(entity) > 0.0D;
    }

    /** Whether it is in one of those a player can swim in. The molten ones are too thick for that. */
    public static boolean inRunny(Entity entity) {
        return entity.getFluidHeight(RUNNY) > 0.0D;
    }

    /** Added to {@code Entity}. */
    public interface Depth {
        /** How deep the entity is in the fluids that move like {@code type}. */
        default double getFluidTypeHeight(FluidType type) {
            Entity self = (Entity) (Object) this;
            if (type == NeoForgeMod.WATER_TYPE.value()) {
                return self.getFluidHeight(FluidTags.WATER);
            }
            return self.getFluidHeight(type.motionScale() < RUNNY_PUSH ? MOLTEN : RUNNY);
        }

        default boolean isInFluidType(FluidType type) {
            return getFluidTypeHeight(type) > 0.0D;
        }
    }

    /** Added to {@code LivingEntity}. */
    public interface Jump {
        /** A stroke up. It is the same in every fluid. */
        default void jumpInFluid(FluidType type) {
            ((LivingEntity) (Object) this).jumpInLiquid(FluidTags.WATER);
        }
    }

    private FluidMovement() {}
}
