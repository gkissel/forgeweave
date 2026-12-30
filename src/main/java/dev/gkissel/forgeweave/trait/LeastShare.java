package dev.gkissel.forgeweave.trait;

import java.util.function.Consumer;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * A share of the blow, and of the mining speed, that nothing can take away (issue #1735's
 * {@code undeniable}). {@link CombatSeam#leastShare} says what it holds against: the target's armor and
 * effects, never an immunity or a limit another mod sets.
 *
 * @param damage the share of a blow that always arrives
 * @param damageToPlayers the same, against a player
 * @param mining the share of the mining speed left under water, in the air and with Mining Fatigue
 */
public record LeastShare(float damage, float damageToPlayers, float mining) implements Trait {

    @Override
    public void combatSeams(Consumer<CombatSeam> out) {
        out.accept(new CombatSeam() {
            @Override
            public float leastShare(LivingEntity target) {
                return target instanceof Player ? damageToPlayers : damage;
            }
        });
    }

    @Override
    public float breakSpeed(ItemStack stack, Player player, BlockState state, float originalSpeed, float speed) {
        float left = penalties(player);
        return left > 0.0F && left < mining ? speed + originalSpeed * (mining / left - 1.0F) : speed;
    }

    /** What is left of the speed after the three things {@code Player#getDigSpeed} takes off it. */
    private static float penalties(Player player) {
        float left = 1.0F;
        if (player.hasEffect(MobEffects.MINING_FATIGUE)) {
            left *= switch (player.getEffect(MobEffects.MINING_FATIGUE).getAmplifier()) {
                case 0 -> 0.3F;
                case 1 -> 0.09F;
                case 2 -> 0.0027F;
                default -> 8.1E-4F;
            };
        }
        if (player.isEyeInFluid(FluidTags.WATER)) {
            left *= Math.min(1.0F, (float) player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED));
        }
        return player.onGround() ? left : left / 5.0F;
    }
}
