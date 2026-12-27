package dev.gkissel.forgeweave.client;

import java.lang.ref.WeakReference;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.movement.Air;
import dev.gkissel.forgeweave.movement.DoubleJump;

/**
 * What the jump key does in the air (issue #1498), in this order:
 *
 * <ol>
 *   <li>A player who can fly, by game mode or by Creative Flight, keeps the key for flying.
 *   <li>A new press uses Double Jump, once each time off the ground. A press in the first 0.25 seconds
 *       waits for them to pass.
 *   <li>The next new press is vanilla's: it opens an elytra.
 * </ol>
 *
 * <p>Only the key counts. This event is posted before auto-jump writes its own jump into the input, so
 * auto-jump never reaches it.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
final class AirControls {

    private static WeakReference<LocalPlayer> of = new WeakReference<>(null);
    private static boolean wasDown;
    private static int airTicks;
    private static boolean jumped;
    private static boolean waiting;
    /** The key is still down from a press that was ours, so vanilla must not read it as one of its own. */
    private static boolean taken;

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
        if (taken) {
            Input keys = input.keyPresses;
            input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), false, keys.shift(), keys.sprint());
        }
    }

    private static void land() {
        airTicks = 0;
        jumped = false;
        waiting = false;
        taken = false;
    }

    private AirControls() {}
}
