package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.recipe.GatedSmeltingRecipe;

import javax.annotation.Nullable;

/**
 * Has a furnace take what one of our recipes makes of the very thing in it, and as many as it makes. Vanilla
 * takes the result off the recipe itself and always one of it.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class AbstractFurnaceBlockEntityMixin {
    @WrapOperation(method = {"canBurn", "burn"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/Recipe;getResultItem(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack forgeweave$assemble(Recipe<?> recipe, HolderLookup.Provider registries, Operation<ItemStack> original,
            @Local(argsOnly = true) NonNullList<ItemStack> items) {
        return recipe instanceof GatedSmeltingRecipe ours ? ours.assemble(new SingleRecipeInput(items.get(0)), registries)
                : original.call(recipe, registries);
    }

    @ModifyReturnValue(method = "canBurn", at = @At("RETURN"))
    private static boolean forgeweave$room(boolean fits, @Local(argsOnly = true) RegistryAccess registries,
            @Local(argsOnly = true) @Nullable RecipeHolder<?> recipe, @Local(argsOnly = true) NonNullList<ItemStack> items) {
        if (!fits || recipe == null || !(recipe.value() instanceof GatedSmeltingRecipe ours)) {
            return fits;
        }
        ItemStack made = ours.assemble(new SingleRecipeInput(items.get(0)), registries);
        return items.get(2).getCount() + made.getCount() <= made.getMaxStackSize();
    }

    @WrapOperation(method = "burn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;grow(I)V"))
    private static void forgeweave$count(ItemStack output, int one, Operation<Void> original, @Local(argsOnly = true) @Nullable RecipeHolder<?> recipe,
            @Local(argsOnly = true) RegistryAccess registries, @Local(argsOnly = true) NonNullList<ItemStack> items) {
        original.call(output, recipe != null && recipe.value() instanceof GatedSmeltingRecipe ours
                ? ours.assemble(new SingleRecipeInput(items.get(0)), registries).getCount() : one);
    }
}
