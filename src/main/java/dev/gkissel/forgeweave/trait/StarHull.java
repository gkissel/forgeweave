package dev.gkissel.forgeweave.trait;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.combat.Protection;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * Stellar steel's worn side (issue #1331): protection against fire and explosions on each piece, and no
 * fall damage for a wearer in four pieces of it who stands under the open sky at night.
 *
 * <p>The four are counted by trait, so a set of several weights or with other parts mixed in still counts.
 * A broken piece doesn't, the same as for every other worn trait.
 *
 * @param amount protection per piece against either; {@code 1} is 1/25 of the blow after armor
 */
public record StarHull(float amount) implements Trait {
    private static final EquipmentSlot[] SET = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    @Override
    public void onDefend(CombatDefense defense, DefendedBlow blow) {
        DamageSource source = defense.source();
        if (Protection.CAN_PROTECT.test(source) && (source.is(Protection.FIRE_PROTECTION) || source.is(Protection.BLAST_PROTECTION))) {
            blow.addProtection(amount);
        }
        if (blow.damage() > 0.0F && source.is(DamageTypeTags.IS_FALL) && isUnderTheStars(defense) && wearsFullSet(defense.defender())) {
            blow.setDamage(0.0F);
            TraitFeedback.fire(this, TraitFeedback.Kind.WARD, defense.level(), defense.defender());
        }
    }

    private static boolean isUnderTheStars(CombatDefense defense) {
        return defense.level().isDarkOutside() && defense.level().canSeeSky(defense.defender().blockPosition());
    }

    private static boolean wearsFullSet(LivingEntity wearer) {
        for (EquipmentSlot slot : SET) {
            ItemStack piece = wearer.getItemBySlot(slot);
            if (!(piece.getItem() instanceof ArmorPieceItem) || ToolItem.isBroken(piece)
                    || ForgeweaveTraits.of(piece).stream().noneMatch(StarHull.class::isInstance)) {
                return false;
            }
        }
        return true;
    }
}
