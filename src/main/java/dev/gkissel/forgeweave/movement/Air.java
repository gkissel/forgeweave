package dev.gkissel.forgeweave.movement;

import net.minecraft.world.entity.player.Player;

import dev.gkissel.forgeweave.block.SlimeChannelMovement;

/** Where a player stands, or does not, for the modifiers that act in the air (issue #1498). Same answer on both sides. */
public final class Air {

    /** Whether something holds {@code player} up, which gives them back what each time off the ground is worth. */
    public static boolean landed(Player player) {
        return stands(player) || player.isPassenger() || player.onClimbable()
                || !player.getInBlockState().getFluidState().isEmpty()
                || SlimeChannelMovement.isInChannel(player); // swimming as well, with no fluid to show for it
    }

    /**
     * Whether {@code player} is on the ground where they really are. Vanilla's server also moves a player by
     * itself in their own tick and then puts them back, so its {@link Player#onGround} can come from ground
     * the player has yet to reach. Only their client's is taken at its word.
     */
    private static boolean stands(Player player) {
        return player.onGround() && (player.level().isClientSide()
                || !player.level().noCollision(player, player.getBoundingBox().expandTowards(0.0D, -NEAR, 0.0D)));
    }

    /** Blocks under the feet that still count as standing: whoever stands does so exactly on top of something. */
    private static final double NEAR = 0.01D;

    /**
     * Whether {@code player} is in open air under their own weight: not standing, swimming, climbing,
     * riding, flying or gliding on wings. A player who can fly never is, so the jump key stays theirs for
     * flying.
     */
    public static boolean falls(Player player) {
        return player.isAlive() && !landed(player) && !player.isSpectator() && !player.isSleeping()
                && !player.getAbilities().mayfly && !player.isFallFlying() && !player.isAutoSpinAttack();
    }

    private Air() {}
}
