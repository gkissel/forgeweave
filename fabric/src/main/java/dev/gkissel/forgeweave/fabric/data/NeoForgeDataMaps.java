package dev.gkissel.forgeweave.fabric.data;

import java.util.function.Function;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.material.Fluid;

/** Facts about other mods' entries. NeoForge reads them from datapacks, Fabric from the mods' own code. */
public final class NeoForgeDataMaps {
    /** A fact about entries of one registry. */
    public record DataMap<R, T>(Function<Holder<R>, T> lookup) {}

    public static final DataMap<Fluid, FluidTemperature> FLUID_TEMPERATURES = new DataMap<>(
            fluid -> new FluidTemperature(FluidVariantAttributes.getTemperature(FluidVariant.of(fluid.value()))));

    /** Added to the game's registry holders. */
    public interface Lookup<R> {
        @Nullable
        @SuppressWarnings("unchecked")
        default <T> T getData(DataMap<R, T> map) {
            return map.lookup().apply((Holder<R>) this);
        }
    }

    private NeoForgeDataMaps() {}
}
