package dev.gkissel.forgeweave.fabric.event;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.world.damagesource.DamageSource;

/**
 * One blow on its way through a living entity, from the moment it is known to land until everything it
 * causes is over. Blows nest: a blow that sets off another one keeps its own container, see {@link #outer}.
 */
public final class DamageContainer {

    /** The steps of vanilla's own damage reduction a blow can change. Forgeweave only changes this one. */
    public enum Reduction {
        ARMOR
    }

    /** Turns what a step was about to take off into what it takes off. */
    @FunctionalInterface
    public interface IReductionFunction {
        float modify(DamageContainer container, float reduction);
    }

    private final DamageSource source;
    private final float original;
    /** The blow this one interrupted, on the same entity. */
    @Nullable
    final DamageContainer outer;
    private float damage;
    private float blocked;
    /** What a shield stopped of it, and how much the shield wears by. */
    float shieldDamage;
    /** Whether the reductions were settled and the event about the outcome is still due. */
    boolean settled;
    int cooldownTicks;
    @Nullable
    private List<IReductionFunction> armor;

    DamageContainer(DamageSource source, float original, @Nullable DamageContainer outer, int cooldownTicks) {
        this.source = source;
        this.original = original;
        this.damage = original;
        this.outer = outer;
        this.cooldownTicks = cooldownTicks;
    }

    public DamageSource getSource() {
        return source;
    }

    /** What the blow was worth before anything touched it. */
    public float getOriginalDamage() {
        return original;
    }

    /** What is left of it at this point. Once it has landed, the health it took. */
    public float getNewDamage() {
        return damage;
    }

    public void setNewDamage(float damage) {
        this.damage = damage;
    }

    public float getBlockedDamage() {
        return blocked;
    }

    void setBlockedDamage(float blocked) {
        this.blocked = blocked;
    }

    void addModifier(Reduction type, IReductionFunction function) {
        if (armor == null) {
            armor = new ArrayList<>(2);
        }
        armor.add(function);
    }

    /** Absorption has taken its share, and this is what health pays. */
    public void absorbed(float left) {
        this.damage = left;
    }

    /** What armor leaves of {@link #getNewDamage}, given what vanilla's formula alone would leave. */
    float afterArmor(float vanilla) {
        if (armor == null) {
            return vanilla;
        }
        float reduction = damage - vanilla;
        for (IReductionFunction function : armor) {
            reduction = function.modify(this, reduction);
        }
        return damage - reduction;
    }
}
