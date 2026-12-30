package dev.gkissel.forgeweave.trait;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * What the wearer does costs less food (issue #1735's {@code long_road}): sprinting, jumping, swimming,
 * mining and fighting. Natural healing asks for its food another way and costs the same.
 *
 * @param share how much of the exhaustion one piece takes off
 */
public record SaveExhaustion(float share) implements Trait {

    @Override
    public float exhaustionCut(ItemStack piece, Player wearer) {
        return share;
    }
}
