package dev.gkissel.forgeweave.fabric.mixin;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import dev.gkissel.forgeweave.fabric.item.IItemExtension;
import dev.gkissel.forgeweave.fabric.item.ItemAbilities;
import dev.gkissel.forgeweave.fabric.item.ItemAbility;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.gkissel.forgeweave.fabric.item.ItemPropertiesExtension;

/** What a plain item answers to {@link IItemExtension}: vanilla's behavior. */
@Mixin(Item.class)
abstract class ItemMixin implements IItemExtension {
    @Unique
    private boolean forgeweave$combinesNot;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void forgeweave$properties(Item.Properties properties, CallbackInfo info) {
        forgeweave$combinesNot = ItemPropertiesExtension.NO_COMBINE_REPAIR.contains(properties);
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        return amount;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return ItemAttributeModifiers.EMPTY;
    }

    @Override
    public boolean canPerformAction(ItemInstance stack, ItemAbility ability) {
        return ability == ItemAbilities.SWORD_SWEEP && stack.typeHolder().is(ItemTags.SWORDS)
                || ability == ItemAbilities.SHEARS_DIG && (Object) this == Items.SHEARS;
    }

    @Override
    public AABB getSweepHitBox(ItemStack stack, Player player, Entity target) {
        return target.getBoundingBox().inflate(1.0, 0.25, 1.0);
    }

    @Override
    public int getEnchantmentLevel(ItemInstance stack, Holder<Enchantment> enchantment) {
        return stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(enchantment);
    }

    @Override
    public ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        return stack.getEnchantments();
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return enchantment.value().isSupportedItem(stack);
    }

    @Override
    public boolean isCombineRepairable(ItemStack stack) {
        return !forgeweave$combinesNot;
    }

    @Override
    public boolean hasCustomEntity(ItemStack stack) {
        return false;
    }

    @Override
    @Nullable
    public Entity createEntity(Level level, Entity location, ItemStack stack) {
        return null;
    }

    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        return stack.is(ItemTags.PIGLIN_SAFE_ARMOR);
    }

    @Override
    public boolean isGazeDisguise(ItemStack stack, Player player, @Nullable LivingEntity entity) {
        return stack.is(ItemTags.GAZE_DISGUISE_EQUIPMENT);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        return false;
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {}

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return true;
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return true;
    }

    // ---------------------------------------------------------------- the two Fabric API asks about itself

    /** Overrides {@code FabricItem}'s default, which is always true. */
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return !ItemHooks.answers(newStack) || shouldCauseReequipAnimation(oldStack, newStack, false);
    }

    /** Overrides {@code FabricItem}'s default, which is always false. */
    public boolean allowContinuingBlockBreaking(Player player, ItemStack oldStack, ItemStack newStack) {
        return ItemHooks.answers(newStack) && !shouldCauseBlockBreakReset(oldStack, newStack);
    }
}
