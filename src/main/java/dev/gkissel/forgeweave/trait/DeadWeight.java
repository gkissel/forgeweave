package dev.gkissel.forgeweave.trait;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.combat.Protection;

/**
 * Bedrockium's worn side (issue #1482): protection against every blow, paid for in walking speed. Both add
 * up piece by piece and stop when the piece breaks.
 *
 * @param protection per piece; {@code 1} is 1/25 of the blow after armor
 * @param slowdown the share of the wearer's base speed one piece takes
 */
public record DeadWeight(float protection, float slowdown) implements Trait {

    @Override
    public void onDefend(CombatDefense defense, DefendedBlow blow) {
        if (Protection.CAN_PROTECT.test(defense.source())) {
            blow.addProtection(protection);
        }
    }

    @Override
    public void armorAttributes(ResourceLocation id, EquipmentSlot slot, ItemAttributeModifiers.Builder out) {
        new MovementBonus(MovementBonus.Kind.MOVEMENT_SPEED, -slowdown).armorAttributes(id, slot, out);
    }
}
