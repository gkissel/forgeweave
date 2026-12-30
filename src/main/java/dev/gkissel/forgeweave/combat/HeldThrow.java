package dev.gkissel.forgeweave.combat;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * Right click that throws (issue #1326): held for a moment, the weapon flies when the button is let go. What
 * leaves the hand is up to {@link Launch}: the tool itself, or one of the many an ammo tool holds.
 *
 * @param launch puts the projectile in the world and takes from the hand what it costs
 * @param windUpTicks ticks it has to be held before letting go throws it
 * @param speed blocks per tick it leaves the hand with
 */
public record HeldThrow(Launch launch, int windUpTicks, float speed) implements ToolUseAction {

    /** What a throw does. It is only asked while the hand holds a tool that works. */
    @FunctionalInterface
    public interface Launch {
        /** @return what flies, or {@code null} if nothing does, and then the hand still has all it had */
        @Nullable
        Entity launch(ServerLevel level, Player player, InteractionHand hand, float speed);
    }

    /** Held, not charged to a limit: vanilla's own "forever", an hour. */
    private static final int HOLD_TICKS = 72000;

    /** {@link #windUpTicks} for this wielder, whom a trait can make faster. The throw and its pose both ask here. */
    public int ticksToAim(ItemStack stack, LivingEntity user) {
        return ForgeweaveTraits.windUpTicks(stack, user, windUpTicks);
    }

    @Override
    public UseAnim animation() {
        return UseAnim.SPEAR;
    }

    @Override
    public int durationTicks() {
        return HOLD_TICKS;
    }

    @Override
    public void onRelease(ItemStack stack, ServerLevel level, LivingEntity user, int heldTicks) {
        if (heldTicks < ticksToAim(stack, user) || ToolItem.isBroken(stack) || !(user instanceof Player player)
                || player.getItemInHand(player.getUsedItemHand()) != stack) {
            return;
        }
        Entity thrown = launch.launch(level, player, player.getUsedItemHand(), speed);
        if (thrown == null) {
            return;
        }
        level.playSound(null, thrown, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
    }
}
