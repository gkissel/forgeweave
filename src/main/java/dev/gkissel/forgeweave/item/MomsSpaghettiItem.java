package dev.gkissel.forgeweave.item;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.world.Containers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Mom's Spaghetti, ported from Tinkers' Construct 2 (1.12.2) {@code ItemMomsSpaghetti} (branch 1.12
 * @ c01173c, MIT).
 *
 * <p>Upstream is a tool-like food: 100 uses (a "durability" bar), 2 nourishment and 0.2 saturation
 * per bite, eaten in 10 ticks. A beetroot soup modifier ("sauce") adds 0.2 saturation, and once
 * sauced, three different cooked meats ("meat") add 1 nourishment. Upstream applies both through
 * the Tinkers' tool station; Forgeweave's modifier system is tool-only, so this port keeps the same
 * numbers on a single item and applies them with sneak + right-click instead:
 * <ul>
 *   <li>sneak + use with beetroot soup in the off hand: add sauce (the soup is consumed, a bowl is returned);</li>
 *   <li>sneak + use once sauced, carrying three different cooked meats among beef, chicken, mutton
 *       and porkchop: consume one of each, add meat (+1 nourishment);</li>
 *   <li>sneak + use with wheat in the off hand while damaged: restore one use per wheat.</li>
 * </ul>
 * Both flags ride the stack's vanilla custom-data component ({@code sauce}, {@code meat}), so the
 * state survives save/reload without registering a new data component.
 */
public class MomsSpaghettiItem extends Item {
    public static final int MAX_USES = 100;
    private static final String TAG_SAUCE = "sauce";
    private static final String TAG_MEAT = "meat";
    private static final Item[] MEATS = {
            Items.COOKED_BEEF, Items.COOKED_CHICKEN, Items.COOKED_MUTTON, Items.COOKED_PORKCHOP
    };

    public MomsSpaghettiItem(Properties properties) {
        super(properties);
    }

    public static int uses(ItemStack stack) {
        return Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
    }

    public static boolean hasSauce(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr(TAG_SAUCE, false);
    }

    public static boolean hasMeat(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr(TAG_MEAT, false);
    }

    private static void setFlag(ItemStack stack, String tag) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, compound -> compound.putBoolean(tag, true));
    }

    public static int nourishment(ItemStack stack) {
        return 2 + (hasMeat(stack) ? 1 : 0);
    }

    public static float saturationModifier(ItemStack stack) {
        return 0.2F + (hasSauce(stack) ? 0.2F : 0.0F);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            return season(stack, player) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        if (uses(stack) > 0 && player.canEat(false)) {
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    private static boolean season(ItemStack stack, Player player) {
        ItemStack offhand = player.getOffhandItem();
        if (stack.getDamageValue() > 0 && offhand.is(Items.WHEAT)) {
            offhand.shrink(1);
            stack.setDamageValue(stack.getDamageValue() - 1);
            return true;
        }
        boolean sauce = hasSauce(stack);
        boolean meat = hasMeat(stack);
        if (!sauce) {
            if (offhand.is(Items.BEETROOT_SOUP)) {
                offhand.shrink(1);
                if (!player.getInventory().add(new ItemStack(Items.BOWL))) {
                    Containers.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), new ItemStack(Items.BOWL));
                }
                setFlag(stack, TAG_SAUCE);
                return true;
            }
            return false;
        }
        if (!meat) {
            Set<Item> present = new HashSet<>();
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack slot = player.getInventory().getItem(i);
                for (Item candidate : MEATS) {
                    if (slot.is(candidate)) {
                        present.add(candidate);
                    }
                }
            }
            if (present.size() < 3) {
                return false;
            }
            int taken = 0;
            Set<Item> used = new HashSet<>();
            for (int i = 0; i < player.getInventory().getContainerSize() && taken < 3; i++) {
                ItemStack slot = player.getInventory().getItem(i);
                if (slot.isEmpty()) {
                    continue;
                }
                for (Item candidate : MEATS) {
                    if (slot.is(candidate) && !used.contains(candidate)) {
                        used.add(candidate);
                        slot.shrink(1);
                        taken++;
                        break;
                    }
                }
            }
            if (taken >= 3) {
                setFlag(stack, TAG_MEAT);
                return true;
            }
            return false;
        }
        return false;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide() && entity instanceof Player player) {
            player.getFoodData().eat(nourishment(stack), saturationModifier(stack));
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, level.getRandom().nextFloat() * 0.1F + 0.9F);
            if (stack.getDamageValue() < stack.getMaxDamage()) {
                stack.setDamageValue(stack.getDamageValue() + 1);
            }
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 10;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.EAT;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> builder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, builder, flag);
        builder.accept(Component.translatable("item.forgeweave.moms_spaghetti.uses", uses(stack)).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.forgeweave.moms_spaghetti.nourishment", nourishment(stack)).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.forgeweave.moms_spaghetti.saturation", (int) Math.round(saturationModifier(stack) * 100.0F)).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("item.forgeweave.moms_spaghetti.hint").withStyle(ChatFormatting.DARK_GRAY));
        if (hasMeat(stack)) {
            builder.accept(Component.translatable("item.forgeweave.moms_spaghetti.tooltip3").withStyle(ChatFormatting.ITALIC));
        } else if (hasSauce(stack)) {
            builder.accept(Component.translatable("item.forgeweave.moms_spaghetti.tooltip2").withStyle(ChatFormatting.ITALIC));
        } else {
            builder.accept(Component.translatable("item.forgeweave.moms_spaghetti.tooltip1").withStyle(ChatFormatting.ITALIC));
        }
    }
}
