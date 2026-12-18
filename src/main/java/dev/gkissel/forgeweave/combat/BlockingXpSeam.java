package dev.gkissel.forgeweave.combat;

import java.util.function.Consumer;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.item.PlateShieldItem;
import dev.gkissel.forgeweave.tool.ToolLeveling;

/**
 * Blocking XP (docs/SCOPE.md M7, D-M7-10; issue #920), ported from Tinkers' Tool Leveling's
 * {@code ModToolLeveling#onBlock} and its battlesign-specific {@code onLivingHurt} handler (MIT): the
 * tool a player is actively blocking with earns {@code max(1, round(originalDamage))} XP -- the
 * <em>incoming</em> damage, not what the block ultimately absorbed, which is upstream's own choice
 * and is kept here. Reads {@link CombatDefense#using()} (this tool is the active item) and
 * {@link CombatDefense#blocking()} (that active item has the BLOCK use animation) together, matching
 * upstream's {@code player.getActiveItemStack() == tool} gate.
 *
 * <p>No separate code for the battlesign's projectile reflect: {@link ForgeweaveInnates.Deflect}
 * already zeroes a blocked projectile's damage earlier in the same {@link CombatSeam#incomingHit}
 * chain, but this seam still runs and still grants off {@code originalDamage}, which {@link
 * CombatSeams} fixes for the whole chain before any seam adjusts it -- so upstream's separate
 * {@code max(1, round(amount))} battlesign case falls out of the one general rule rather than needing
 * its own hook.
 */
public final class BlockingXpSeam implements CombatSeam {
    public static final BlockingXpSeam INSTANCE = new BlockingXpSeam();

    private BlockingXpSeam() {}

    /** Registered once in {@code Forgeweave}: applies to every Forgeweave tool. */
    public static void collect(ItemStack weapon, Consumer<CombatSeam> out) {
        out.accept(INSTANCE);
    }

    /** What a blow has to deal before vanilla charges a shield durability for it ({@code PlateShieldItem}'s {@code blocks_attacks}). */
    private static final float SHIELD_WEAR_DAMAGE = 3.0F;

    /**
     * The shield's XP (issue #1261), registered on the game event bus in {@code Forgeweave}. It does
     * not use {@link #incomingHit}, which pays for holding a stance whether or not the blow was
     * stopped. A shield is paid only for a blow it really blocked, {@code max(1, round(blocked))}, and
     * only when:
     *
     * <ul>
     *   <li>the blow was hard enough to wear the shield, so every point of XP costs durability;
     *   <li>something living that is not a player dealt it, so two players cannot level each other's
     *       shields and a dispenser cannot level one alone;
     *   <li>it was not thorns, so two thorny blockers cannot feed each other.
     * </ul>
     */
    public static void onShieldBlock(LivingShieldBlockEvent event) {
        DamageSource source = event.getDamageSource();
        if (event.getBlocked() && event.getBlockedDamage() >= SHIELD_WEAR_DAMAGE
                && event.getEntity() instanceof ServerPlayer player
                && player.getUseItem().getItem() instanceof PlateShieldItem
                && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof Player)
                && !source.is(DamageTypes.THORNS)) {
            ToolLeveling.addXp(player.getUseItem(), Math.max(1, Math.round(event.getBlockedDamage())), player);
        }
    }

    @Override
    public float incomingHit(CombatDefense defense, float originalDamage, float damage) {
        if (defense.tool().getItem() instanceof PlateShieldItem) {
            return damage; // paid by onShieldBlock
        }
        if (defense.using() && defense.blocking() && defense.defender() instanceof ServerPlayer player) {
            ToolLeveling.addXp(defense.tool(), Math.max(1, Math.round(originalDamage)), player);
        }
        return damage;
    }
}
