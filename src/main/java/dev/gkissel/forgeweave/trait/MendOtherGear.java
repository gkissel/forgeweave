package dev.gkissel.forgeweave.trait;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * Working with the tool repairs the most worn of the wielder's other Forgeweave gear (issue #1735's
 * {@code throughflow}): what they wear, their hotbar and their off hand. It writes the durability
 * directly, so it spends and makes neither experience nor energy, and it leaves a Broken item to the
 * station.
 *
 * @param amount the durability a repair gives back
 * @param cooldownTicks how long until the next repair, whichever tool makes it
 */
public record MendOtherGear(int amount, int cooldownTicks) implements Trait {

    @Override
    public void onCombatHit(CombatHit hit, float damageDealt) {
        if (damageDealt > 0.0F) {
            mend(hit.weapon(), hit.level(), hit.attacker());
        }
    }

    @Override
    public void afterBlockBreak(ItemStack stack, ServerLevel level, BlockState state, BlockPos pos,
            LivingEntity breaker, boolean effective) {
        if (state.getDestroySpeed(level, pos) > 0.0F) {
            mend(stack, level, breaker);
        }
    }

    private void mend(ItemStack working, ServerLevel level, LivingEntity wielder) {
        if (!(wielder instanceof Player player)) {
            return;
        }
        WielderState state = WielderState.of(player);
        if (level.getGameTime() < state.nextMend) {
            return;
        }
        ItemStack worst = mostWorn(working, player);
        if (worst.isEmpty()) {
            return;
        }
        worst.setDamageValue(worst.getDamageValue() - amount);
        state.nextMend = level.getGameTime() + cooldownTicks;
        TraitFeedback.fire(this, TraitFeedback.Kind.MEND, level, player);
    }

    /** The largest share of durability lost, or empty when nothing else needs a repair. */
    private static ItemStack mostWorn(ItemStack working, Player player) {
        Inventory inventory = player.getInventory();
        ItemStack worst = ItemStack.EMPTY;
        float worstWear = 0.0F;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            boolean reached = Inventory.isHotbarSlot(slot) || slot >= Inventory.INVENTORY_SIZE;
            if (!reached || stack == working || stack.getDamageValue() <= 0 || ToolItem.isBroken(stack)
                    || !(stack.getItem() instanceof ToolItem || stack.getItem() instanceof ArmorPieceItem)) {
                continue;
            }
            float wear = (float) stack.getDamageValue() / stack.getMaxDamage();
            if (wear > worstWear) {
                worst = stack;
                worstWear = wear;
            }
        }
        return worst;
    }
}
