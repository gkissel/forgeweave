package dev.gkissel.forgeweave.caster;

import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.recipe.AlloyRecipe;

/** An alloy an Alloy Caster offers: a loaded recipe and its id, which is how an order asks for it. */
public record Alloy(ResourceLocation id, AlloyRecipe recipe) {
    /** The Alloy Caster's tanks, so an alloy of more fluids is out of its reach. */
    public static final int TANKS = 3;

    private static final String MOLTEN = "molten_";

    public Fluid product() {
        return recipe.result().getFluid();
    }

    /** Which of the inputs {@code fluid} is, or -1. */
    public int input(Fluid fluid) {
        List<FluidStack> inputs = recipe.inputs();
        for (int index = 0; index < inputs.size(); index++) {
            if (inputs.get(index).is(fluid)) {
                return index;
            }
        }
        return -1;
    }

    /** Whether {@code fluid} goes into this alloy or is this alloy. */
    public boolean uses(Fluid fluid) {
        return fluid == product() || input(fluid) >= 0;
    }

    /** "Manyullyn" for Molten Manyullyn. A fluid that is no material's goes by its whole name. */
    public static Component name(Fluid product) {
        ResourceLocation id = BuiltInRegistries.FLUID.getKey(product);
        if (id.getPath().startsWith(MOLTEN)) {
            String key = "material." + id.getNamespace() + "." + id.getPath().substring(MOLTEN.length());
            if (Language.getInstance().has(key)) {
                return Component.translatable(key);
            }
        }
        return product.getFluidType().getDescription();
    }
}
