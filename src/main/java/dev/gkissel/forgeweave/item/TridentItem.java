package dev.gkissel.forgeweave.item;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.movement.TridentDash;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The trident (issue #1326): a jab with the spear's reach at one target, and a throw that comes back with
 * Loyalty. The jab is an ordinary attack, so its cooldown, critical hits and knockback are vanilla's.
 *
 * <p>The reach is an attribute on the main hand, as on {@link SpearItem} and for the same reasons.
 */
public class TridentItem extends MeleeWeaponItem implements ThrownWeapon {

    /** Blocks added to the holder's entity interaction range, 3 for a survival player. */
    public static final double REACH_BONUS = 1.5;
    /** Added to the attack stat for a throw. The stat is the heads' average less 0.5, so a throw deals that plus 4. */
    public static final float THROW_BONUS = 4.5F;
    /** Attacks per second a holder in water or rain gets on top. */
    public static final double WET_ATTACK_SPEED = 0.2;

    private static final AttributeModifier REACH =
            new AttributeModifier(id("trident_reach"), REACH_BONUS, AttributeModifier.Operation.ADD_VALUE);
    private static final AttributeModifier WET_SPEED =
            new AttributeModifier(id("trident_wet"), WET_ATTACK_SPEED, AttributeModifier.Operation.ADD_VALUE);
    private static final Identifier SHARPNESS = id("sharpness");
    private static final Identifier RIPTIDE = id("riptide");
    /** Durability 1 prismarine shard and 1 crystal give back at the station. */
    private static final int SHARD_REPAIR = 25;
    private static final int CRYSTAL_REPAIR = 50;

    public TridentItem(Properties properties) {
        super(properties, ToolConstants.TRIDENT, List.of(), true, ForgeweaveInnates.TIDAL);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    /** Sharpness is for the jab. Everything else that raises the attack stat raises the throw as well. */
    @Override
    public float throwDamage(ItemStack stack) {
        ItemStack plain = stack;
        if (ForgeweaveModifiers.entry(stack, SHARPNESS) != null) {
            plain = stack.copy();
            plain.set(ForgeweaveDataComponents.MODIFIERS.get(),
                    ForgeweaveModifiers.of(stack).stream().filter(entry -> !entry.id().equals(SHARPNESS)).toList());
        }
        float jab = attackDamage(plain);
        return jab <= 0.0F ? 0.0F : jab + THROW_BONUS;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ItemAttributeModifiers base = super.getDefaultAttributeModifiers(stack);
        return base.modifiers().isEmpty() ? base
                : base.withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE, REACH, EquipmentSlotGroup.MAINHAND);
    }

    /** With Riptide it is not thrown: it takes its holder along, where {@link TridentDash#canDash} lets it. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return riptide(stack) > 0 && !isBroken(stack) && !TridentDash.canDash(player, stack)
                ? InteractionResult.FAIL : super.use(level, player, hand);
    }

    /** Both sides, unlike a throw: the player's own client is what moves them. */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        int riptide = riptide(stack);
        if (riptide == 0) {
            return super.releaseUsing(stack, level, user, timeLeft);
        }
        if (user instanceof Player player
                && getUseDuration(stack, user) - timeLeft >= ForgeweaveInnates.TRIDENT_THROW.windUpTicks()) {
            TridentDash.dash(player, stack, riptide);
        }
        return false;
    }

    private static int riptide(ItemStack stack) {
        ModifierEntry entry = ForgeweaveModifiers.entry(stack, RIPTIDE);
        return entry == null ? 0 : entry.level();
    }

    /** Prismarine mends any trident a little, whatever its blades are made of. */
    @Override
    public int fixedRepair(ItemStack item) {
        return item.is(Items.PRISMARINE_CRYSTALS) ? CRYSTAL_REPAIR : item.is(Items.PRISMARINE_SHARD) ? SHARD_REPAIR : 0;
    }

    /** Registered on the game event bus in {@code Forgeweave}. The faster jab, while its holder is wet. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        AttributeInstance speed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (player.level().isClientSide() || speed == null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        boolean faster = held.getItem() instanceof TridentItem && !isBroken(held) && player.isInWaterOrRain();
        if (faster != speed.hasModifier(WET_SPEED.id())) {
            if (faster) {
                speed.addTransientModifier(WET_SPEED);
            } else {
                speed.removeModifier(WET_SPEED.id());
            }
        }
    }

    @Override
    public boolean canPerformAction(ItemInstance stack, ItemAbility itemAbility) {
        return itemAbility == ItemAbilities.TRIDENT_THROW
                ? !stack.getOrDefault(ForgeweaveDataComponents.BROKEN.get(), false) : super.canPerformAction(stack, itemAbility);
    }

    /**
     * Vanilla's Impaling, Channeling and Riptide do nothing here: they ask for vanilla's own item or entity.
     * Modifiers do their work instead.
     */
    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return !enchantment.is(Enchantments.IMPALING) && !enchantment.is(Enchantments.CHANNELING)
                && !enchantment.is(Enchantments.RIPTIDE) && super.supportsEnchantment(stack, enchantment);
    }

    /** What a throw deals, in the Shift tier. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        if (ToolTooltip.detailed(flag) && !isBroken(stack) && stack.has(ForgeweaveDataComponents.TOOL_STATS.get())) {
            tooltip.accept(Component.translatable("tooltip.forgeweave.trident.throw", SpearItem.number(throwDamage(stack)))
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
