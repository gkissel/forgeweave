package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;

/** Slime blocks of other colours stick like the green one. Vanilla's rule for which blocks stick to each other asks this too. */
@Mixin(PistonStructureResolver.class)
abstract class PistonStructureResolverMixin {

    @ModifyReturnValue(method = "isSticky", at = @At("RETURN"))
    private static boolean forgeweave$sticky(boolean sticky, BlockState state) {
        return sticky || state.getBlock().isStickyBlock(state);
    }
}
