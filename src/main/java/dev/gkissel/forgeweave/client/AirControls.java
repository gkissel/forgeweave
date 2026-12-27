package dev.gkissel.forgeweave.client;

import java.lang.ref.WeakReference;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Input;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.movement.Air;
import dev.gkissel.forgeweave.movement.DoubleJump;
import dev.gkissel.forgeweave.movement.SlowGlide;

/**
 * What the jump key does in the air (issue #1498), in this order:
 *
 * <ol>
 *   <li>A player who can fly, by game mode or by Creative Flight, keeps the key for flying.
 *   <li>A new press uses Double Jump, once each time off the ground. A press in the first 0.25 seconds
 *       waits for them to pass.
 *   <li>The next new press is vanilla's: it opens an elytra.
 *   <li>Holding the key while falling uses Slow Glide, for up to 3 seconds each time off the ground. A key
 *       held since the ground waits until they fell 1.5 blocks, so running with jump held stays the same.
 *       An open elytra or a flying player never glides this way.
 * </ol>
 *
 * <p>Only the key counts. This event is posted before auto-jump writes its own jump into the input, so
 * auto-jump never reaches it.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
final class AirControls {

    private static final int TICKS_PER_FLAP = 20;

    private static WeakReference<LocalPlayer> of = new WeakReference<>(null);
    private static boolean wasDown;
    private static int airTicks;
    private static boolean jumped;
    private static boolean waiting;
    /** The key is still down from a press that was ours, so vanilla must not read it as one of its own. */
    private static boolean taken;
    /** The key was pressed since they left the ground, rather than held from there. */
    private static boolean pressedInAir;
    private static boolean gliding;
    private static int glideTicks;

    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) {
            return;
        }
        if (of.get() != player) { // a new world, a respawn or another dimension
            of = new WeakReference<>(player);
            wasDown = true;
            land();
        }
        ClientInput input = event.getInput();
        boolean down = input.keyPresses.jump();
        boolean pressed = down && !wasDown;
        wasDown = down;
        if (Air.landed(player)) {
            glide(player, false);
            land();
            return;
        }
        airTicks++;
        taken &= down;
        if (pressed && !jumped && DoubleJump.canJump(player)) {
            waiting = true;
            taken = true;
        }
        if (waiting && airTicks >= DoubleJump.WAIT_TICKS) {
            waiting = false;
            if (DoubleJump.canJump(player)) {
                jumped = true;
                ClientPacketDistributor.sendToServer(DoubleJump.Payload.INSTANCE);
                DoubleJump.leap(player);
            }
        }
        pressedInAir |= pressed;
        boolean falling = player.getDeltaMovement().y < 0.0D && (pressedInAir || player.fallDistance > SlowGlide.HELD_FALL);
        glide(player, down && falling && glideTicks < SlowGlide.MAX_TICKS && SlowGlide.canGlide(player));
        if (taken) {
            Input keys = input.keyPresses;
            input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), false, keys.shift(), keys.sprint());
        }
    }

    /** One tick with the glide open or shut. It is told to the server when that changes, and heard every second. */
    private static void glide(LocalPlayer player, boolean open) {
        if (open != gliding) {
            gliding = open;
            ClientPacketDistributor.sendToServer(new SlowGlide.Payload(open));
        }
        if (!open) {
            return;
        }
        SlowGlide.slow(player);
        if (glideTicks % TICKS_PER_FLAP == 0) {
            player.playSound(SoundEvents.PHANTOM_FLAP, 0.4F, 1.2F + 0.2F * glideTicks / TICKS_PER_FLAP);
        }
        if (++glideTicks == SlowGlide.MAX_TICKS) {
            // Out of time: a lower, longer sound than the flaps that counted the seconds.
            player.playSound(SoundEvents.PHANTOM_SWOOP, 0.6F, 0.8F);
        }
    }

    private static void land() {
        airTicks = 0;
        jumped = false;
        waiting = false;
        taken = false;
        pressedInAir = false;
        gliding = false;
        glideTicks = 0;
    }

    private AirControls() {}
}
