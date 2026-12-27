package dev.gkissel.forgeweave.trait;

import java.util.function.Consumer;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * Hits harder and mines faster with every experience level the wielder has (issue #1482). It only reads the
 * levels: it never spends or grants experience, so a tool made of experience is no way to make more of it.
 *
 * @param maxLevel the level past which nothing more is added
 */
public record ExperienceLevels(float damagePerLevel, float speedPerLevel, int maxLevel) implements Trait {

    @Override
    public void combatSeams(Consumer<CombatSeam> out) {
        out.accept(new CombatSeam() {
            @Override
            public float preHit(CombatHit hit, float originalDamage, float damage) {
                return damage + damagePerLevel * levels(hit.attacker());
            }
        });
    }

    @Override
    public float breakSpeed(ItemStack stack, Player player, BlockState state, float originalSpeed, float speed) {
        return speed + speedPerLevel * levels(player);
    }

    private int levels(Entity wielder) {
        return wielder instanceof Player player ? Math.min(player.experienceLevel, maxLevel) : 0;
    }
}
