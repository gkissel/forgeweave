package dev.gkissel.forgeweave.trait;

import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.combat.Protection;

/**
 * A stat that rises as the piece wears down -- the M6 armor library's
 * {@code stat_scales_with_wear(stat, coefficient)} (issue #831).
 *
 * <p>The issue asked whether {@code stonebound} generalizes rather than adding a second wear curve.
 * It does: upstream 1.12's {@code TraitStonebound} is exactly {@code wearCurve * 1} on mining speed,
 * so {@code ForgeweaveTraits#STONEBOUND} <em>is</em> {@code stat_scales_with_wear(mining_speed, 1)}
 * now and this class owns the only copy of the curve's application. The curve itself stays where it
 * was, {@code ForgeweaveTraits#wearCurve} ({@code log(lost/72 + 1) * 2}), which {@code jagged} also
 * reads.
 *
 * <p>One record per stat, each with only the hook it uses. As one record with both hooks, the mining
 * half looked like it worked on armor (issue #1481).
 */
public sealed interface StatScalesWithWear extends Trait {

    /** The stats worth scaling; one constant per shipped consumer, {@link Trait}'s own rule. */
    enum Stat {
        /** Mining speed, added only when the tool is effective for the block -- stonebound's shape. */
        MINING_SPEED,
        /** Worn protection, the armor-side mirror ({@code 1} blocks 1/25 of the post-armor blow). */
        PROTECTION
    }

    /** Which stat the curve is spent on. */
    Stat stat();

    /** Multiplied into the curve; {@code 1} is upstream stonebound's own strength. */
    float coefficient();

    static StatScalesWithWear of(Stat stat, float coefficient) {
        return stat == Stat.MINING_SPEED ? new OnMiningSpeed(coefficient) : new OnProtection(coefficient);
    }

    record OnMiningSpeed(float coefficient) implements StatScalesWithWear {
        @Override
        public Stat stat() {
            return Stat.MINING_SPEED;
        }

        @Override
        public float miningSpeed(ItemStack stack, boolean effective, float originalSpeed, float speed) {
            return effective ? speed + ForgeweaveTraits.wearCurve(stack) * coefficient : speed;
        }
    }

    record OnProtection(float coefficient) implements StatScalesWithWear {
        @Override
        public Stat stat() {
            return Stat.PROTECTION;
        }

        @Override
        public void onDefend(CombatDefense defense, DefendedBlow blow) {
            if (Protection.CAN_PROTECT.test(defense.source())) {
                blow.addProtection(ForgeweaveTraits.wearCurve(defense.tool()) * coefficient);
            }
        }
    }
}
