package dev.gkissel.forgeweave.item;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The throwing axe (issue #1499): a broad axe head on a tool handle, built at the Tool Forge and thrown one
 * at a time. Held for 1.5 seconds and let go, it flies end over end and deals half as much again to a target
 * at full health ({@link ForgeweaveInnates#FRANCISCA}). It has no attack in the hand, like every
 * {@link AmmoToolItem}, and it is no axe to a tree.
 *
 * <p>It holds a few heavy throws where the others hold many: {@link #MIN} to {@link #MAX}, one per
 * {@link #DURABILITY_PER_AXE} durability, and each throw costs an even share of what the tool has.
 *
 * <p>The id is {@code francisca} and not an {@code _axe}: Epic Fight gives every item id that ends so the
 * moves of a hand axe.
 */
public class FranciscaItem extends AmmoToolItem {

    static final int DURABILITY_PER_AXE = 75;
    static final int MIN = 2;
    static final int MAX = 5;

    public FranciscaItem(Properties properties) {
        super(properties, ToolConstants.FRANCISCA, ForgeweaveInnates.FRANCISCA);
    }

    @Override
    protected int ammoCost(ItemStack stack) {
        return shareOf(stack.getMaxDamage());
    }

    /** What one throw costs a tool of this durability. */
    static int shareOf(int durability) {
        return Math.max(1, durability / Mth.clamp(durability / DURABILITY_PER_AXE, MIN, MAX));
    }
}
