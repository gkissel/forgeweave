package dev.gkissel.forgeweave.combat;

import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * The armor and toughness a worn Forgeweave set has past vanilla's limits, and what they are worth.
 * Vanilla stops the armor attribute at 30 and toughness at 20, so every point above that does nothing.
 * Here those points close part of the gap between what vanilla already blocks and
 * {@link ForgeweaveConfig#armorReductionCeiling}: {@code g / (g + 10)} of it, where {@code g} is how many
 * effective armor points they would have added against this blow. Zero points change nothing, so there
 * is no jump at the limit, and the gap never closes, so nobody becomes immune.
 *
 * <p>Original Forgeweave design, no upstream counterpart. {@link CombatSeams} owns the events.
 *
 * @param armor armor past {@link #ARMOR_CAP}, from Forgeweave pieces only
 * @param toughness toughness past {@link #TOUGHNESS_CAP}, from Forgeweave pieces only
 */
record ArmorOverflow(float armor, float toughness) {

    static final ArmorOverflow NONE = new ArmorOverflow(0.0F, 0.0F);

    /**
     * Vanilla's attribute maximums ({@code Attributes#ARMOR}, {@code ARMOR_TOUGHNESS}). Constants and not
     * the live maximum: a mod that raises it makes vanilla's own answer better, and
     * {@link CombatSeams} keeps whichever of the two answers is lower instead of adding them.
     */
    static final float ARMOR_CAP = 30.0F;
    static final float TOUGHNESS_CAP = 20.0F;

    /** Effective points that close half the gap. */
    private static final float HALF_GAP = 10.0F;

    /** {@code CombatRules}: 25 effective points would be everything, 20 is the most that count. */
    private static final float EFFECTIVE_DIVISOR = 25.0F;
    private static final float EFFECTIVE_CAP = 20.0F;

    private static final EquipmentSlot[] SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    boolean isEmpty() {
        return armor <= 0.0F && toughness <= 0.0F;
    }

    static ArmorOverflow of(LivingEntity defender) {
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.ARMOR_OVERFLOW)) {
            return NONE;
        }
        return new ArmorOverflow(past(defender, Attributes.ARMOR, ARMOR_CAP),
                past(defender, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_CAP));
    }

    /**
     * What the worn, unbroken Forgeweave pieces carry past {@code cap} on their own. The wearer's whole
     * total is a second limit, so an effect that strips armor strips these points first.
     */
    private static float past(LivingEntity defender, Holder<Attribute> attribute, float cap) {
        float[] worn = {0.0F};
        for (EquipmentSlot slot : SLOTS) {
            ItemStack piece = defender.getItemBySlot(slot);
            if (piece.getItem() instanceof ArmorPieceItem && !ToolItem.isBroken(piece)) {
                piece.forEachModifier(slot, (held, modifier) -> {
                    if (held.equals(attribute) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                        worn[0] += (float) modifier.amount();
                    }
                });
            }
        }
        if (worn[0] <= cap) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(worn[0], (float) unclamped(defender.getAttribute(attribute))) - cap);
    }

    /** {@code AttributeInstance#calculateValue} without its final clamp to the attribute's range. */
    private static double unclamped(AttributeInstance instance) {
        if (instance == null) {
            return 0.0;
        }
        double base = instance.getBaseValue();
        double share = 1.0;
        double total = 1.0;
        for (AttributeModifier modifier : instance.getModifiers()) {
            switch (modifier.operation()) {
                case ADD_VALUE -> base += modifier.amount();
                case ADD_MULTIPLIED_BASE -> share += modifier.amount();
                case ADD_MULTIPLIED_TOTAL -> total *= 1.0 + modifier.amount();
            }
        }
        return base * share * total;
    }

    /** What is left once {@code points} of penetration have been paid; armor only, as penetration is. */
    ArmorOverflow pierced(float points) {
        return new ArmorOverflow(Math.max(0.0F, armor - points), toughness);
    }

    /**
     * What gets through once these points count.
     *
     * @param incoming the blow before armor
     * @param vanilla what vanilla's formula lets through at {@code cappedArmor} and {@code cappedToughness}
     * @param ceiling the largest share of a blow this may block
     */
    float taken(float incoming, float vanilla, float cappedArmor, float cappedToughness, float ceiling) {
        float share = vanilla / incoming;
        float floor = 1.0F - ceiling;
        float base = effective(cappedArmor, cappedToughness, incoming);
        if (isEmpty() || base <= 0.0F || !(share > floor)) {
            return vanilla;
        }
        // An enchantment that cuts armor effectiveness (Breach) cuts these points by the same share.
        float kept = Mth.clamp((1.0F - share) / (Math.min(base, EFFECTIVE_CAP) / EFFECTIVE_DIVISOR), 0.0F, 1.0F);
        float gained = kept * Math.max(0.0F,
                effective(cappedArmor + armor, cappedToughness + toughness, incoming) - base);
        return incoming * (share - (share - floor) * gained / (gained + HALF_GAP));
    }

    /** {@code CombatRules#getDamageAfterAbsorb}'s armor points left against a blow, without its 20-point cap. */
    private static float effective(float armor, float toughness, float incoming) {
        return Math.max(armor - incoming / (2.0F + toughness / 4.0F), armor * 0.2F);
    }
}
