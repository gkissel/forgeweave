package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/** Mining and hitting with gear that {@link ReplacedGear} blocks goes as with an empty hand, and what an attack costs. */
@Mixin(Player.class)
abstract class PlayerMixin {

    /** Sharpness, Knockback, Fire Aspect, Breach, the mace's smash and the wear of a hit all start from this item. */
    @ModifyReturnValue(method = "getWeaponItem", at = @At("RETURN"))
    private ItemStack forgeweave$noReplacedWeapon(ItemStack weapon) {
        return ReplacedGear.usable((Player) (Object) this, weapon);
    }

    @WrapMethod(method = "getDigSpeed")
    private float forgeweave$handSpeed(BlockState state, BlockPos pos, Operation<Float> original) {
        return ReplacedGear.barehanded((Player) (Object) this, () -> original.call(state, pos));
    }

    @WrapMethod(method = "hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z")
    private boolean forgeweave$handHarvest(BlockState state, Operation<Boolean> original) {
        return ReplacedGear.barehanded((Player) (Object) this, () -> original.call(state));
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double forgeweave$handDamage(Player player, Holder<Attribute> attribute, Operation<Double> original) {
        double value = original.call(player, attribute);
        return attribute.is(Attributes.ATTACK_DAMAGE) ? ReplacedGear.attackDamage(player, value) : value;
    }

    /** The item that decides whether the hit sweeps. */
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack forgeweave$noSweep(Player player, InteractionHand hand, Operation<ItemStack> original) {
        return ReplacedGear.usable(player, original.call(player, hand));
    }

    /** A dispenser asks this before it dresses somebody, and drops the item when the answer is no. */
    @ModifyReturnValue(method = "canTakeItem", at = @At("RETURN"))
    private boolean forgeweave$notDressedByDispensers(boolean canTake, ItemStack stack) {
        return canTake && !ReplacedGear.blocks((Player) (Object) this, stack);
    }

    /**
     * An attack and a jump for {@code Trait#exhaustionCut}: no event tells what a player gets hungry from.
     * {@code causeFoodExhaustion} itself is no place for it, since Hunger and a blow taken go through there too.
     *
     * <p>Here and in {@link ServerPlayerMixin} and {@link BlockMixin} the call is wrapped, which stacks with
     * whatever another mod does to it, and {@code require = 0} lets the game start without the trait if one takes
     * the call away. {@code HeldAndWornPairGameTests} checks every one of them.
     */
    @WrapOperation(method = {"attack", "jumpFromGround"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;causeFoodExhaustion(F)V"))
    private void forgeweave$saveExhaustion(Player player, float exhaustion, Operation<Void> original) {
        original.call(player, ForgeweaveTraits.exhaustion(player, exhaustion));
    }
}
