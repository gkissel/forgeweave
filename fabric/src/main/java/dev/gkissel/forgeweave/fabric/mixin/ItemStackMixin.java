package dev.gkissel.forgeweave.fabric.mixin;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;

import dev.gkissel.forgeweave.fabric.item.ItemAbility;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;
import dev.gkissel.forgeweave.fabric.item.ItemStackExtension;

@Mixin(ItemStack.class)
abstract class ItemStackMixin implements ItemStackExtension {

    @Shadow
    public abstract DataComponentPatch getComponentsPatch();

    @Shadow
    public abstract void hurtAndBreak(int amount, ServerLevel level, @Nullable ServerPlayer player, Consumer<Item> onBreak);

    // ---------------------------------------------------------------- durability

    @WrapMethod(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V")
    private void forgeweave$whoseLoss(int amount, LivingEntity owner, EquipmentSlot slot, Operation<Void> original) {
        if (ItemHooks.answers((ItemStack) (Object) this)) {
            ItemHooks.lossBy(owner, () -> original.call(amount, owner, slot));
        } else {
            original.call(amount, owner, slot);
        }
    }

    @ModifyVariable(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private int forgeweave$loss(int amount, @Local(argsOnly = true) @Nullable ServerPlayer player,
            @Local(argsOnly = true) Consumer<Item> onBreak) {
        return ItemHooks.loss((ItemStack) (Object) this, amount, player, onBreak);
    }

    @Override
    public void hurtAndBreak(int amount, ServerLevel level, @Nullable LivingEntity owner, Consumer<Item> onBroken) {
        ServerPlayer player = owner instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        if (owner == null || player != null) {
            hurtAndBreak(amount, level, player, onBroken);
        } else {
            ItemHooks.lossBy(owner, () -> hurtAndBreak(amount, level, (ServerPlayer) null, onBroken));
        }
    }

    // ---------------------------------------------------------------- attributes

    @ModifyExpressionValue(method = {
            "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Lorg/apache/commons/lang3/function/TriConsumer;)V",
            "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object forgeweave$modifiers(Object own) {
        return ItemHooks.attributes((ItemStack) (Object) this, (ItemAttributeModifiers) own);
    }

    @Override
    public ItemAttributeModifiers getAttributeModifiers() {
        ItemStack self = (ItemStack) (Object) this;
        return ItemHooks.attributes(self, self.getComponents().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY));
    }

    // ---------------------------------------------------------------- questions passed on to the item

    @Override
    public int getEnchantmentLevel(Holder<Enchantment> enchantment) {
        ItemStack self = (ItemStack) (Object) this;
        return self.getItem().getEnchantmentLevel(self, enchantment);
    }

    @Override
    public boolean supportsEnchantment(Holder<Enchantment> enchantment) {
        ItemStack self = (ItemStack) (Object) this;
        return self.getItem().supportsEnchantment(self, enchantment);
    }

    @Override
    public boolean isPrimaryItemFor(Holder<Enchantment> enchantment) {
        return supportsEnchantment(enchantment) && enchantment.value().isPrimaryItem((ItemStack) (Object) this);
    }

    @Override
    public boolean canPerformAction(ItemAbility ability) {
        ItemStack self = (ItemStack) (Object) this;
        return self.getItem().canPerformAction(self, ability);
    }

    @Override
    public boolean isComponentsPatchEmpty() {
        return getComponentsPatch().isEmpty();
    }
}
