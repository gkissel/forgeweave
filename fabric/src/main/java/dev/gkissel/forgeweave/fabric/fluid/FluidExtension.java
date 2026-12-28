package dev.gkissel.forgeweave.fabric.fluid;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.material.Fluid;

/** Added to {@code Fluid}: its name and sounds, through Fabric's attributes so other mods' fluids answer too. */
public interface FluidExtension {
    default Component getDescription() {
        return FluidVariantAttributes.getName(FluidVariant.of((Fluid) this));
    }

    default int getLightEmission() {
        return FluidVariantAttributes.getLuminance(FluidVariant.of((Fluid) this));
    }

    @Nullable
    default SoundEvent getSound(SoundAction action) {
        return action.equals(SoundActions.BUCKET_EMPTY)
                ? FluidVariantAttributes.getEmptySound(FluidVariant.of((Fluid) this)) : null;
    }
}
