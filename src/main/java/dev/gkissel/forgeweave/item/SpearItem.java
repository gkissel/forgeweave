package dev.gkissel.forgeweave.item;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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
import dev.gkissel.forgeweave.combat.SpearAttack;
import dev.gkissel.forgeweave.tool.SpearTier;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolStats;

/**
 * The spear (issue #1261): a {@link MeleeWeaponItem} with a long reach, whose two attacks are
 * {@link SpearAttack}'s and whose pace comes from its head ({@link SpearTier}).
 *
 * <p>The reach is vanilla's own {@code entity_interaction_range} attribute and nothing else, so the
 * client's crosshair pick, the server's check on the attack packet and every other mod that reads the
 * attribute agree on it. It is added on top of {@link ToolItem#getDefaultAttributeModifiers} rather
 * than stored on the stack, which is what takes it away while the spear is Broken: the superclass
 * answers {@code EMPTY} then, and there is nothing here to add to. It has an id of its own, so the
 * Far Reach modifier's bonus to the same attribute stacks with it.
 *
 * <p>It mines nothing, like vanilla's trident.
 */
public class SpearItem extends MeleeWeaponItem {

    /** Blocks added to the holder's entity interaction range, 3 for a survival player. */
    public static final double REACH_BONUS = 1.5;

    private static final AttributeModifier REACH = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "spear_reach"), REACH_BONUS,
            AttributeModifier.Operation.ADD_VALUE);

    /** When each entity last swung its spear, in its own ticks. Client side only, for {@code client.SpearPose}. */
    public static final Map<LivingEntity, Integer> SWINGS = new WeakHashMap<>();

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

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (user instanceof ServerPlayer player) {
            SpearAttack.chargeTick(player, stack, getUseDuration(stack, user) - remaining);
        }
    }

    /** The charge in numbers, in the Shift tier: {@link SpearTier}'s row for this spear's head. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (!ToolTooltip.detailed(flag) || !canStab(stack)) {
            return;
        }
        SpearTier tier = SpearTier.of(stack);
        tooltip.add(Component.translatable("tooltip.forgeweave.spear.charge",
                number(tier.delay() / 20.0F), number(tier.speedDamage())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.forgeweave.spear.stages", number(tier.dismountTicks() / 20.0F),
                number(tier.dismountSpeed()), number(tier.knockbackTicks() / 20.0F),
                number(tier.damageTicks() / 20.0F)).withStyle(ChatFormatting.GRAY));
    }

    private static String number(float value) {
        return new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(value);
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        if (entity.level().isClientSide && hand == InteractionHand.MAIN_HAND) {
            SWINGS.put(entity, entity.tickCount);
        }
        return super.onEntitySwing(stack, entity, hand);
    }

    /** {@link ToolItem} ties this to the durability a hit costs; a spear is cheap to hit with but no axe. */
    @Override
    public boolean canDisableShield(ItemStack stack, ItemStack shield, LivingEntity entity, LivingEntity attacker) {
        return false;
    }
}
