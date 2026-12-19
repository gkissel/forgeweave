package dev.gkissel.forgeweave.item;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.SpearTier;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolStats;

/**
 * The spear (issue #1261): a {@link MeleeWeaponItem} with a long reach that stabs and charges with
 * vanilla's own spear components, filled from what {@link SpearTier} gives its head
 * ({@link #updateAttacks}). {@code combat.SpearThrust} holds what those components can't say.
 *
 * <p>The reach is in two places. {@code attack_range} is what vanilla's two spear attacks read. The
 * {@code entity_interaction_range} attribute is what everything else reads, other mods included, and it
 * is added on top of {@link ToolItem#getDefaultAttributeModifiers} rather than stored on the stack, which
 * is what takes it away while the spear is Broken. It has an id of its own, so the Far Reach modifier's
 * bonus to the same attribute stacks with it.
 *
 * <p>It mines nothing, like vanilla's trident.
 */
public class SpearItem extends MeleeWeaponItem {

    /** Blocks added to the holder's entity interaction range, 3 for a survival player. */
    public static final double REACH_BONUS = 1.5;

    private static final AttributeModifier REACH = new AttributeModifier(
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "spear_reach"), REACH_BONUS,
            AttributeModifier.Operation.ADD_VALUE);

    /** A player's own reach, without and with creative mode. */
    private static final float PLAYER_REACH = 3.0F;
    private static final float CREATIVE_REACH = 5.0F;
    /** The four numbers vanilla gives all of its spears: the two reach ones, then contact and lunge. */
    private static final float HITBOX_MARGIN = 0.125F;
    private static final float MOB_REACH = 0.5F;
    private static final int CONTACT_TICKS = 10;
    private static final float FORWARD_MOVEMENT = 0.38F;
    private static final float TICKS_PER_SECOND = 20.0F;

    private static final List<DataComponentType<?>> ATTACKS = List.of(DataComponents.PIERCING_WEAPON,
            DataComponents.KINETIC_WEAPON, DataComponents.ATTACK_RANGE, DataComponents.MINIMUM_ATTACK_CHARGE,
            DataComponents.SWING_ANIMATION, DataComponents.USE_EFFECTS);

    public SpearItem(Properties properties) {
        super(properties, ToolConstants.SPEAR, List.of(), true, ForgeweaveInnates.SPEAR_THRUST);
    }

    /** Whether {@code stack} is a spear left click stabs with. A Broken one is a stick like any other Broken tool. */
    public static boolean canStab(ItemStack stack) {
        return stack.getItem() instanceof SpearItem && !isBroken(stack)
                && stack.has(ForgeweaveDataComponents.TOOL_STATS.get());
    }

    /** What modifiers and traits add to this spear's own attack stat, for the charge, which does not use the stat. */
    public float bonusDamage(ItemStack stack) {
        ToolStats.Stats stats = stack.get(ForgeweaveDataComponents.TOOL_STATS.get());
        return stats == null ? 0.0F : attackDamage(stack) - cutoffDamage(stats.attackDamage());
    }

    @Override
    protected float baseAttackSpeed(ItemStack stack) {
        return 1.0F / SpearTier.of(stack).cooldown();
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ItemAttributeModifiers base = super.getDefaultAttributeModifiers(stack);
        return base.modifiers().isEmpty() ? base
                : base.withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE, REACH, EquipmentSlotGroup.MAINHAND);
    }

    /**
     * Brings the stack's spear components in line with its head, its modifiers and whether it is Broken.
     * Vanilla reads them off the stack and nowhere else, so they are kept up to date from {@link
     * #inventoryTick}, the one place every way of changing a tool passes through.
     */
    public static void updateAttacks(ItemStack stack) {
        if (!canStab(stack)) {
            ATTACKS.forEach(type -> restore(stack, type));
            return;
        }
        SpearTier tier = SpearTier.of(stack);
        float reach = (float) stack.getAttributeModifiers().modifiers().stream()
                .filter(entry -> entry.attribute().is(Attributes.ENTITY_INTERACTION_RANGE))
                .mapToDouble(entry -> entry.modifier().amount()).sum();
        stack.set(DataComponents.PIERCING_WEAPON, new PiercingWeapon(true, false,
                Optional.of(SoundEvents.SPEAR_ATTACK), Optional.of(SoundEvents.SPEAR_HIT)));
        stack.set(DataComponents.KINETIC_WEAPON, new KineticWeapon(CONTACT_TICKS, Math.round(tier.delay()),
                KineticWeapon.Condition.ofAttackerSpeed(Math.round(tier.dismountTicks()), tier.dismountSpeed()),
                KineticWeapon.Condition.ofAttackerSpeed(Math.round(tier.knockbackTicks()), SpearTier.KNOCKBACK_SPEED),
                KineticWeapon.Condition.ofRelativeSpeed(Math.round(tier.damageTicks()), SpearTier.DAMAGE_SPEED),
                FORWARD_MOVEMENT, tier.speedDamage(),
                Optional.of(SoundEvents.SPEAR_USE), Optional.of(SoundEvents.SPEAR_HIT)));
        // Vanilla's own start 2 blocks out. Ours reach all the way in, for less damage: see SpearThrust.
        stack.set(DataComponents.ATTACK_RANGE, new AttackRange(0.0F, PLAYER_REACH + reach, 0.0F,
                CREATIVE_REACH + reach, HITBOX_MARGIN, MOB_REACH));
        stack.set(DataComponents.MINIMUM_ATTACK_CHARGE, 1.0F);
        stack.set(DataComponents.SWING_ANIMATION, new SwingAnimation(SwingAnimationType.STAB,
                Math.round(tier.cooldown() * TICKS_PER_SECOND)));
        stack.set(DataComponents.USE_EFFECTS, new UseEffects(true, false, 1.0F));
    }

    private static <T> void restore(ItemStack stack, DataComponentType<T> type) {
        stack.set(type, stack.getPrototype().get(type));
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);
        updateAttacks(stack);
    }

    /** Breaking ends a charge at once. */
    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        int applied = super.damageItem(stack, amount, entity, onBroken);
        if (isBroken(stack)) {
            updateAttacks(stack);
            if (entity != null && entity.getUseItem() == stack) {
                entity.stopUsingItem();
            }
        }
        return applied;
    }

    /** The charge, the way {@code Item#use} starts one; {@link ToolItem#use} answers for tools without it. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        KineticWeapon charge = player.getItemInHand(hand).get(DataComponents.KINETIC_WEAPON);
        if (charge == null) {
            return super.use(level, player, hand);
        }
        player.startUsingItem(hand);
        charge.makeSound(player);
        return InteractionResult.CONSUME;
    }

    /**
     * Vanilla's spear damage. Not through the {@code damage_type} component, because a source made from
     * that always names the main hand as its weapon, and an off-hand spear charges with its own modifiers.
     */
    @Nullable
    @Override
    public DamageSource getItemDamageSource(LivingEntity attacker) {
        ItemStack active = attacker.getActiveItem();
        ItemStack spear = active.getItem() instanceof SpearItem ? active : attacker.getMainHandItem();
        if (!canStab(spear)) {
            return null;
        }
        return new DamageSource(attacker.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(DamageTypes.SPEAR), attacker) {
            @Override
            public ItemStack getWeaponItem() {
                return spear;
            }
        };
    }

    /** The charge in numbers, in the Shift tier: {@link SpearTier}'s row for this spear's head. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        if (!ToolTooltip.detailed(flag) || !canStab(stack)) {
            return;
        }
        SpearTier tier = SpearTier.of(stack);
        tooltip.accept(Component.translatable("tooltip.forgeweave.spear.charge",
                number(tier.delay() / 20.0F), number(tier.speedDamage())).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.forgeweave.spear.stages", number(tier.dismountTicks() / 20.0F),
                number(tier.dismountSpeed()), number(tier.knockbackTicks() / 20.0F),
                number(tier.damageTicks() / 20.0F)).withStyle(ChatFormatting.GRAY));
    }

    private static String number(float value) {
        return new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(value);
    }
}
