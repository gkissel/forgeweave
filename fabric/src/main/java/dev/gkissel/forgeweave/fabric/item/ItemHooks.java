package dev.gkissel.forgeweave.fabric.item;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import dev.gkissel.forgeweave.item.StoredAttributes;

/** What the item mixins call. */
public final class ItemHooks {

    private static final Set<String> QUESTIONS = new HashSet<>();

    static {
        for (Method method : IItemExtension.class.getMethods()) {
            QUESTIONS.add(method.getName());
        }
    }

    /** Whether a class of items answers anything in {@link IItemExtension} its own way. */
    private static final ClassValue<Boolean> ANSWERS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> at = type; at != null && at != Item.class; at = at.getSuperclass()) {
                for (Method method : at.getDeclaredMethods()) {
                    if (QUESTIONS.contains(method.getName())) {
                        return true;
                    }
                }
            }
            return false;
        }
    };

    public static boolean answers(Item item) {
        return ANSWERS.get(item.getClass());
    }

    public static boolean answers(ItemStack stack) {
        return answers(stack.getItem());
    }

    // ---------------------------------------------------------------- durability

    /** Who wears the item down, for the length of one loss: vanilla only passes players along. */
    @Nullable
    private static LivingEntity owner;

    /** Runs {@code loss} with {@code by} known to {@link #loss}. */
    public static void lossBy(LivingEntity by, Runnable loss) {
        LivingEntity before = owner;
        owner = by;
        try {
            loss.run();
        } finally {
            owner = before;
        }
    }

    public static int loss(ItemStack stack, int amount, @Nullable ServerPlayer player, Consumer<ItemStack> onBroken) {
        if (!answers(stack)) {
            return amount;
        }
        LivingEntity by = player != null ? player : owner;
        owner = null; // only the first loss is theirs, not one the item's own answer sets off
        return stack.getItem().damageItem(stack, amount, by, onBroken);
    }

    // ---------------------------------------------------------------- components

    /**
     * The modifiers the game counts: what is really stored, else the item's. {@code read} is what a read of the
     * component gave. For our gear that is made for other mods and lacks a reach on entities ({@link StoredAttributes}).
     */
    public static ItemAttributeModifiers attributes(ItemStack stack, ItemAttributeModifiers read) {
        ItemAttributeModifiers own = read;
        if (StoredAttributes.isOurs(stack)) {
            ItemAttributeModifiers stored = stack.getComponents().get(DataComponents.ATTRIBUTE_MODIFIERS);
            own = stored == null ? ItemAttributeModifiers.EMPTY : stored;
        }
        return own.modifiers().isEmpty() && answers(stack) ? stack.getItem().getDefaultAttributeModifiers(stack) : own;
    }

    public static int enchantmentLevel(ItemInstance stack, Holder<Enchantment> enchantment, int own) {
        Item item = stack.typeHolder().value();
        return answers(item) ? item.getEnchantmentLevel(stack, enchantment) : own;
    }

    public static ItemEnchantments enchantments(ItemStack stack, ItemEnchantments own) {
        if (!answers(stack)) {
            return own;
        }
        HolderLookup.RegistryLookup<Enchantment> lookup = CommonHooks.resolveLookup(Registries.ENCHANTMENT);
        return lookup == null ? own : stack.getItem().getAllEnchantments(stack, lookup);
    }

    /** The stack for something that only reads components: a copy that stores every enchantment in play, or itself. */
    public static ItemStack withAllEnchantments(ItemStack stack) {
        ItemEnchantments own = stack.getEnchantments();
        ItemEnchantments all = enchantments(stack, own);
        if (all.equals(own)) {
            return stack;
        }
        ItemStack copy = stack.copy();
        copy.set(DataComponents.ENCHANTMENTS, all);
        return copy;
    }

    private ItemHooks() {}
}
