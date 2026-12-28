package dev.gkissel.forgeweave.gametest.hook;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.extensions.IItemExtension;

/**
 * An item that answers every stack-aware method Forgeweave's own items do, but only for the one stack a
 * test names in {@link #active}. Every other stack of it is a plain item. The attribute modifiers go by
 * the durability lost instead, because the game compares and copies stacks before it reads them.
 */
public class HookProbeItem extends Item implements IItemExtension {

    /** The one stack the hooks answer for. Any other stack of this item is a plain one. */
    @Nullable
    public static ItemStack active;
    /** What the hooks were asked, for the test that set {@link #active}. */
    public static final List<String> ASKED = new ArrayList<>();
    /** {@link #damageItem} takes this much off each loss. */
    public static int spared;

    /** A stack with this much durability lost cuts like shears. */
    public static final int CUTS_LIKE_SHEARS = 9;

    public static final ResourceLocation ATTACK_ID = ResourceLocation.fromNamespaceAndPath("forgeweave_hooktest", "attack");

    public HookProbeItem(Item.Properties properties) {
        super(properties);
    }

    public static void answerFor(@Nullable ItemStack stack) {
        active = stack;
        spared = 0;
        ASKED.clear();
    }

    public static String asked() {
        String all = String.join(" | ", ASKED);
        ASKED.clear();
        return all;
    }

    private static boolean answers(Object stack) {
        return active != null && stack == active;
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        if (!answers(stack)) {
            return amount;
        }
        ASKED.add("damage " + amount + (entity == null ? "" : " by " + entity.getType().toShortString()));
        return Math.max(0, amount - spared);
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return stack.getDamageValue() != 7 ? ItemAttributeModifiers.EMPTY : ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(ATTACK_ID, 5.0, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        return ability == ItemAbilities.SWORD_SWEEP && answers(stack)
                || ability == ItemAbilities.SHEARS_DIG && stack.getOrDefault(DataComponents.DAMAGE, 0) == CUTS_LIKE_SHEARS;
    }

    @Override
    public AABB getSweepHitBox(ItemStack stack, Player player, Entity target) {
        return target.getBoundingBox().inflate(2.5, 0.25, 2.5);
    }

    @Override
    public int getEnchantmentLevel(ItemStack stack, Holder<Enchantment> enchantment) {
        int own = stack.getEnchantments().getLevel(enchantment);
        return answers(stack) && enchantment.is(Enchantments.UNBREAKING) ? own + 3 : own;
    }

    @Override
    public ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        ItemEnchantments.Mutable all = new ItemEnchantments.Mutable(stack.getEnchantments());
        if (answers(stack)) {
            all.set(lookup.getOrThrow(Enchantments.SHARPNESS), 5);
        }
        return all.toImmutable();
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return answers(stack) && enchantment.is(Enchantments.POWER);
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean hasCustomEntity(ItemStack stack) {
        return answers(stack);
    }

    @Override
    public Entity createEntity(Level level, Entity location, ItemStack stack) {
        // A class of its own: both loaders only replace entities of exactly ItemEntity's class.
        ItemEntity entity = new ItemEntity(level, location.getX(), location.getY(), location.getZ(), stack) {};
        entity.setDeltaMovement(location.getDeltaMovement());
        entity.setPickUpDelay(123);
        entity.addTag("custom");
        return entity;
    }

    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        return answers(stack);
    }

    @Override
    public boolean isEnderMask(ItemStack stack, Player player, EnderMan enderMan) {
        return answers(stack);
    }

    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
        return answers(stack);
    }

    @Override
    public boolean canElytraFly(ItemStack stack, LivingEntity entity) {
        return answers(stack);
    }

    @Override
    public boolean elytraFlightTick(ItemStack stack, LivingEntity entity, int flightTicks) {
        if (answers(stack)) {
            ASKED.add("glide " + flightTicks);
        }
        return answers(stack) && flightTicks < 3;
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        if (answers(stack)) {
            ASKED.add("swing " + hand);
        }
        return answers(stack) && spared < 0;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (!answers(stack)) {
            return InteractionResult.PASS;
        }
        ASKED.add("use first " + context.getHand());
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (answers(stack)) {
            ASKED.add("left click " + entity.getType().toShortString());
        }
        return answers(stack) && spared < 0;
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (answers(stack)) {
            ASKED.add("stop using " + count);
        }
    }
}
