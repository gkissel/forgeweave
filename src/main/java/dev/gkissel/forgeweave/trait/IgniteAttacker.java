package dev.gkissel.forgeweave.trait;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * Whoever strikes the wearer directly catches fire, longer for every piece worn (issue #1482).
 *
 * <p>Vanilla keeps the longest burn and doesn't add them up, so each piece counts the whole set itself. The
 * pieces are counted by trait, so mixed weights and other parts still count, and a broken piece doesn't.
 *
 * @param secondsPerPiece how long one worn piece burns the attacker
 */
public record IgniteAttacker(int secondsPerPiece) implements Trait {
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    @Override
    public void onDefend(CombatDefense defense, DefendedBlow blow) {
        LivingEntity attacker = ForgeweaveTraits.directAttacker(defense);
        int pieces = attacker == null || attacker.fireImmune() ? 0 : piecesWorn(defense.defender());
        if (pieces > 0) {
            attacker.igniteForSeconds(secondsPerPiece * pieces);
            TraitFeedback.fire(this, TraitFeedback.Kind.BURN, defense.level(), attacker);
        }
    }

    private int piecesWorn(LivingEntity wearer) {
        int pieces = 0;
        for (EquipmentSlot slot : WORN) {
            ItemStack piece = wearer.getItemBySlot(slot);
            if (piece.getItem() instanceof ArmorPieceItem && !ToolItem.isBroken(piece)
                    && ForgeweaveTraits.of(piece).contains(this)) {
                pieces++;
            }
        }
        return pieces;
    }
}
