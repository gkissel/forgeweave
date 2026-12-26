package dev.gkissel.forgeweave.trait;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;

/**
 * A blow that would kill the wearer is spent on the piece instead -- the M6 armor library's
 * {@code death_save(cooldown, cost)} (issue #831), covering both the self-sacrificing revive and
 * the energy-funded variant: the cost is durability today, and #830's {@code EnergyBuffer} can
 * become a second cost kind when a material wants one.
 *
 * <p>Two honest limits, both deliberate:
 *
 * <ul>
 *   <li>It reads the <em>pre-mitigation</em> damage, because that is what {@code Trait#onDefend}
 *       sees. A blow armor alone would have survived can therefore spend the save. ponytail: the
 *       alternative is a second hook at {@code LivingDamageEvent.Pre} for one behaviour; a save
 *       that fires slightly early is a smaller cost than a seam nothing else needs.
 *   <li>It leaves the wearer on whatever health they had. Negating the blow is the whole grant --
 *       no heal, no invulnerability -- so the cooldown is what stops the next blow from being free.
 * </ul>
 *
 * <p>The piece must be able to pay {@link #durabilityCost} without breaking, so a nearly-dead piece
 * simply has no save left in it. Stateful (the cooldown is a {@link TraitStacks} component on the
 * piece, ticked down by {@code ForgeweaveTraits#decayStack} like every other stacking trait), so it
 * carries a save-compat fixture: {@code fixtures/save_compat/m831_armor_stacking_state.snbt}.
 *
 * @param cooldownTicks how long after a save before this piece can save again
 * @param durabilityCost what the save costs the piece
 */
public record DeathSave(int cooldownTicks, int durabilityCost) implements Trait {

    @Override
    public void onDefend(CombatDefense defense, DefendedBlow blow) {
        LivingEntity defender = defense.defender();
        if (blow.damage() < defender.getHealth() || blow.damage() <= 0.0F) {
            return;
        }
        if (shieldWillStop(defender, defense.source(), blow.damage())) {
            return; // #1261: a raised shield is about to stop it, so it kills nobody and buys no save.
        }
        ItemStack piece = defense.tool();
        if (ForgeweaveTraits.stackTicksRemaining(piece, ForgeweaveDataComponents.DEATH_SAVE_COOLDOWN.get()) > 0) {
            return;
        }
        if (piece.getMaxDamage() - piece.getDamageValue() <= durabilityCost) {
            return;
        }
        blow.setDamage(0.0F);
        piece.hurtAndBreak(durabilityCost, defender, defense.slot());
        piece.set(ForgeweaveDataComponents.DEATH_SAVE_COOLDOWN.get(), new TraitStacks(1, cooldownTicks));
        TraitFeedback.fire(this, TraitFeedback.Kind.SAVE, defense.level(), defender);
    }

    /**
     * Whether the raised shield is about to take this whole blow. 26.1 has no side-effect-free question
     * for it ({@code LivingEntity#applyItemBlocking} also wears the shield), so this asks the same
     * {@code blocks_attacks} component the same things.
     */
    private static boolean shieldWillStop(LivingEntity defender, DamageSource source, float damage) {
        ItemStack shield = defender.getItemBlockingWith();
        Vec3 from = source.getSourcePosition();
        if (shield == null || from == null
                || source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getPierceLevel() > 0) {
            return false;
        }
        BlocksAttacks block = shield.get(DataComponents.BLOCKS_ATTACKS);
        if (block.bypassedBy().filter(types -> types.contains(source.typeHolder())).isPresent()) {
            return false;
        }
        Vec3 facing = Vec3.directionFromRotation(0.0F, defender.getYHeadRot());
        Vec3 towards = from.subtract(defender.position()).multiply(1.0, 0.0, 1.0).normalize();
        return block.resolveBlockedDamage(source, damage, Math.acos(facing.dot(towards))).orElse(0.0F) >= damage;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, LivingEntity holder) {
        ForgeweaveTraits.decayStack(stack, ForgeweaveDataComponents.DEATH_SAVE_COOLDOWN.get());
    }

    /**
     * Issue #1112: how long until the piece can save again. Nothing while it is ready, which is the
     * state a player assumes anyway -- the line exists to explain a save that did <em>not</em> fire.
     */
    @Override
    public void stateLines(ItemStack stack, Consumer<Component> out) {
        int remaining = ForgeweaveTraits.stackTicksRemaining(stack,
                ForgeweaveDataComponents.DEATH_SAVE_COOLDOWN.get());
        if (remaining <= 0) {
            return;
        }
        out.accept(Component.translatable("tooltip.forgeweave.trait.death_save.cooldown",
                        StationText.formatNumber(remaining / 20.0F))
                .withStyle(ChatFormatting.GRAY));
    }
}
