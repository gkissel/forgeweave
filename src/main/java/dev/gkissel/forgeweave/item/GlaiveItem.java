package dev.gkissel.forgeweave.item;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.AABB;

import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The glaive (issue #1261): long reach and a wide sweep, paid for with a weaker hit than a
 * broadsword's. Forgeweave's own shape, with no upstream counterpart.
 *
 * <p>Both halves are vanilla's (ADR-0005). Reach is an entity interaction range modifier. The sweep
 * is the one {@link Player#attack} already runs for any item that answers
 * {@link ItemAbilities#SWORD_SWEEP}: this class answers it, widens the box and raises the sweeping
 * damage ratio. Vanilla then decides when a swing sweeps (full charge, on the ground, not sprinting,
 * not a critical hit), skips allies, applies Sweeping Edge and charges durability once for the swing.
 *
 * <p>That is why {@link ForgeweaveInnates#WIDE_SWEEP} has no seam. A sweeping seam like the
 * broadsword's would hit every extra target a second time.
 */
public class GlaiveItem extends MeleeWeaponItem {

    /** Added to vanilla's 3 block entity reach. */
    public static final double REACH_BONUS = 1.5;
    /** Extra targets take 1 + this share of the hit. Vanilla clamps the attribute to 1. */
    public static final double SWEEP_DAMAGE_RATIO = 0.4;
    /** How far past the struck target the sweep box reaches on each side. Vanilla's is 1 block. */
    public static final double SWEEP_WIDTH = 2.0;
    /** Vanilla's own height margin for the same box. */
    private static final double SWEEP_HEIGHT = 0.25;

    private static final Identifier REACH_ID =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "glaive_reach");
    private static final Identifier SWEEP_DAMAGE_ID =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "glaive_sweep");

    public GlaiveItem(Properties properties) {
        super(properties, ToolConstants.GLAIVE, BlockTags.SWORD_EFFICIENT, true, ForgeweaveInnates.WIDE_SWEEP);
    }

    @Override
    public boolean canPerformAction(ItemInstance stack, ItemAbility itemAbility) {
        return super.canPerformAction(stack, itemAbility)
                || itemAbility == ItemAbilities.SWORD_SWEEP && !stack.getOrDefault(ForgeweaveDataComponents.BROKEN.get(), false);
    }

    @Override
    public AABB getSweepHitBox(ItemStack stack, Player player, Entity target) {
        return target.getBoundingBox().inflate(SWEEP_WIDTH, SWEEP_HEIGHT, SWEEP_WIDTH);
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ItemAttributeModifiers modifiers = super.getDefaultAttributeModifiers(stack);
        // Empty means Broken or unassembled: no attack attributes, so no reach either.
        if (modifiers.modifiers().isEmpty()) {
            return modifiers;
        }
        return modifiers
                .withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE,
                        new AttributeModifier(REACH_ID, REACH_BONUS, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .withModifierAdded(Attributes.SWEEPING_DAMAGE_RATIO,
                        new AttributeModifier(SWEEP_DAMAGE_ID, SWEEP_DAMAGE_RATIO, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND);
    }
}
