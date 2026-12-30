package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.event.EventHooks;

import org.spongepowered.asm.mixin.Mixin;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** The harvest check as other mods answer it. The game's half is in {@code PlayerMixin}. */
@Mixin(value = EventHooks.class, remap = false)
abstract class EventHooksMixin {
    @WrapMethod(method = "doPlayerHarvestCheck")
    private static boolean forgeweave$handHarvest(Player player, BlockState state, BlockGetter level, BlockPos pos, Operation<Boolean> original) {
        return ReplacedGear.barehanded(player, () -> original.call(player, state, level, pos));
    }
}
