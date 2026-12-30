package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CopperGolemStatueBlock;
import net.minecraft.world.level.block.WeatheringCopperGolemStatueBlock;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** A copper golem and its statue look for an axe themselves. One that {@link ReplacedGear} blocks is none to them. */
@Mixin({CopperGolem.class, CopperGolemStatueBlock.class, WeatheringCopperGolemStatueBlock.class})
abstract class AxeClicksMixin {
    @WrapOperation(method = {"mobInteract", "useItemOn"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean forgeweave$replacedAxeIsNoAxe(ItemStack stack, TagKey<Item> tag, Operation<Boolean> original,
            @Local(argsOnly = true) Player player) {
        return original.call(stack, tag) && !ReplacedGear.blocks(player, stack);
    }
}
