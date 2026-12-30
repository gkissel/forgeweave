package dev.gkissel.forgeweave.combat;

import java.util.function.Supplier;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;

import dev.gkissel.forgeweave.entity.ThrownToolEntity;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * Right click that throws the tool itself (issue #1326): held for a moment, it flies when the button is let
 * go. For any {@code ToolItem} that is a {@code ThrownWeapon}.
 *
 * @param projectile what it flies as
 * @param windUpTicks ticks it has to be held before letting go throws it
 * @param speed blocks per tick it leaves the hand with
 */
public record HeldThrow(Supplier<? extends EntityType<? extends ThrownToolEntity>> projectile, int windUpTicks,
        float speed) implements ToolUseAction {

    /** Held, not charged to a limit: vanilla's own "forever", an hour. */
    private static final int HOLD_TICKS = 72000;

    @Override
    public ItemUseAnimation animation() {
        return ItemUseAnimation.TRIDENT;
    }

    @Override
    public int durationTicks() {
        return HOLD_TICKS;
    }

    @Override
    public void onRelease(ItemStack stack, ServerLevel level, LivingEntity user, int heldTicks) {
        if (heldTicks < windUpTicks || ToolItem.isBroken(stack) || !(user instanceof Player player)
                || player.getItemInHand(player.getUsedItemHand()) != stack) {
            return;
        }
        ThrownToolEntity thrown = ThrownToolEntity.launch(projectile.get(), level, player, player.getUsedItemHand(), speed);
        if (thrown == null) {
            return;
        }
        level.playSound(null, thrown, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
    }
}
